package de.willuhn.jameica.hbci.server.hbci;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.rmi.RemoteException;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalQueries;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.validation.SchemaFactory;

import org.kapott.hbci.sepa.SepaVersion;
import org.kapott.hbci.tools.StringUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.server.SepaTerminUeberweisungImpl;
import de.willuhn.logging.Logger;

/**
 * Bearbeitet nur explizit geaenderte Felder im Bankdokument. Anders als beim
 * Neuaufbau bleiben dabei auch Zahlungsdaten erhalten, die unsere Maske und
 * der HBCI4Java-Generator nicht abbilden (z.B. InstrId, Adressen, Strd).
 */
final class SepaTerminPain
{
  private final Document document;
  private final String namespace;
  private final Element header;
  private final Element payment;
  private final Element transaction;
  private final URL schema;

  private SepaTerminPain(Document document) throws Exception
  {
    this.document = document;
    this.namespace = document.getDocumentElement().getNamespaceURI();
    require(namespace != null && namespace.startsWith("urn:iso:std:iso:20022:tech:xsd:pain.001."),
        "Unbekanntes PAIN-Schema");
    SepaVersion version = SepaVersion.byURN(namespace);
    this.schema = SepaTerminPain.class.getResource("/" + version.getFile());
    require(schema != null,"PAIN-Schema ist lokal nicht vorhanden");
    validate();
    Element initiation = required(document.getDocumentElement(),"CstmrCdtTrfInitn");
    this.header = required(initiation,"GrpHdr");
    this.payment = required(initiation,"PmtInf");
    this.transaction = required(payment,"CdtTrfTxInf");
    checkPayment();
  }

  static SepaTerminPain parse(String xml) throws Exception
  {
    require(xml != null,"PAIN-Dokument fehlt");
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
    factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
    factory.setXIncludeAware(false);
    factory.setExpandEntityReferences(false);
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
    javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
    builder.setErrorHandler(new DefaultHandler()
    {
      public void error(SAXParseException e) throws SAXParseException { throw e; }
      public void fatalError(SAXParseException e) throws SAXParseException { throw e; }
    });
    // HBCI4Java liefert XML als Binaerstring, nicht als bereits dekodierten Text.
    return new SepaTerminPain(builder.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.ISO_8859_1))));
  }

  static void read(String xml, SepaTerminUeberweisungImpl target, Konto konto) throws RemoteException
  {
    String account = konto.getIban();
    // Die angezeigten Vergleichswerte sind auch dann gueltig, wenn wir die
    // XML-Zusatzdaten nicht auswerten koennen. Erst das frische Dokument vor
    // dem Senden entscheidet ueber die sichere Ausfuehrbarkeit der Aktion.
    target.setAttribute("srciban",account);
    target.setAttribute("bank_orderid",target.getOrderID());
    target.setAttribute("bank_iban",target.getGegenkontoNummer());
    target.setAttribute("bank_bic",target.getGegenkontoBLZ());
    target.setAttribute("bank_name",target.getGegenkontoName());
    target.setAttribute("bank_betrag",Double.valueOf(target.getBetrag()));
    target.setAttribute("bank_zweck",target.getZweck());
    target.setAttribute("bank_termin",target.getTermin());
    final SepaTerminPain pain;
    try
    {
      pain = parse(xml);
      pain.checkAccount(account);
    }
    catch (Exception e)
    {
      // XML-Fehler koennen Zahlungsdaten enthalten: niemals deren Meldung loggen.
      Logger.warn("SEPA-Terminzahlung: XML-Zusatzdaten beim Abruf nicht auswertbar (" + e.getClass().getSimpleName() + ")");
      return;
    }
    Map<String,String> values = pain.values();
    target.setPmtInfId(values.get("pmtinfid"));
    target.setEndtoEndId(values.get("endtoendid"));
    target.setPurposeCode(values.get("purposecode"));
    target.setAttribute("sepaid",text(pain.header,"MsgId"));
    target.setAttribute("srcname",text(pain.payment,"Dbtr/Nm"));
    target.setAttribute("srciban",text(pain.payment,"DbtrAcct/Id/IBAN"));
    target.setAttribute("srcbic",pain.bic(pain.payment,"DbtrAgt"));
    target.setAttribute("bank_endtoendid",target.getEndtoEndId());
    target.setAttribute("bank_pmtinfid",target.getPmtInfId());
    target.setAttribute("bank_purposecode",target.getPurposeCode());
  }

  /**
   * Ausschliesslich die sechs Eingabefelder vergleichen. Nicht angezeigte
   * XML-Zusatzdaten bleiben aus dem frischen Dokument erhalten.
   */
  static Map<String,String> baseline(SepaTerminUeberweisung order) throws RemoteException
  {
    Map<String,String> values = new LinkedHashMap<String,String>();
    values.put("name",(String)order.getAttribute("bank_name"));
    values.put("iban",(String)order.getAttribute("bank_iban"));
    values.put("bic",(String)order.getAttribute("bank_bic"));
    values.put("usage",(String)order.getAttribute("bank_zweck"));
    values.put("amount",amount((Number)order.getAttribute("bank_betrag")));
    values.put("date",date((java.util.Date)order.getAttribute("bank_termin")));
    return values;
  }

  static Map<String,String> displayed(SepaTerminUeberweisung order) throws RemoteException
  {
    Map<String,String> values = new LinkedHashMap<String,String>();
    values.put("name",order.getGegenkontoName());
    values.put("iban",order.getGegenkontoNummer());
    values.put("bic",order.getGegenkontoBLZ());
    values.put("usage",order.getZweck());
    values.put("amount",amount(order.getBetrag()));
    values.put("date",date(order.getTermin()));
    return values;
  }

  static Map<String,String[]> changes(Map<String,String> before, Map<String,String> after)
  {
    Map<String,String[]> changes = new LinkedHashMap<String,String[]>();
    for (String key : before.keySet())
      if (!Objects.equals(normalize(before.get(key)),normalize(after.get(key))))
        changes.put(key,new String[]{normalize(before.get(key)),normalize(after.get(key))});
    return changes;
  }

  void checkUnchanged(Map<String,String> expected)
  {
    Map<String,String> current = values();
    // Auch beim Loeschen keine andere als die angezeigte Zahlung bestaetigen.
    // Das gilt fuer alle Eingabefelder, nicht nur fuer vom Nutzer geaenderte.
    for (String key : expected.keySet())
      require(Objects.equals(normalize(current.get(key)),normalize(expected.get(key))),
          "Bankauftrag wurde zwischenzeitlich geaendert (" + key + "); bitte Bestand neu laden");
  }

  void apply(Map<String,String[]> changes)
  {
    Map<String,String> current = values();
    for (Map.Entry<String,String[]> entry : changes.entrySet())
    {
      String[] change = entry.getValue();
      String bank = normalize(current.get(entry.getKey()));
      require(Objects.equals(bank,change[0]),
          "Bankauftrag wurde zwischenzeitlich geaendert (" + entry.getKey() + "); bitte Bestand neu laden");
    }
    // Abhaengige, nicht editierbare Informationen nicht stillschweigend
    // entwerten: eine neue IBAN mit der alten Glaeubigeridentitaet waere falsch.
    if (changes.containsKey("name") || changes.containsKey("iban"))
    {
      Element creditor = required(transaction,"Cdtr");
      require(!hasOtherChildren(creditor,"Nm") && child(transaction,"UltmtCdtr") == null &&
          child(transaction,"RltdRmtInf") == null && child(transaction,"RmtInf/Strd") == null,
          "Empfaenger hat zusaetzliche Identitaets- oder Referenzdaten; Aenderung hier nicht sicher moeglich");
    }
    if (changes.containsKey("usage"))
    {
      Element remittance = child(transaction,"RmtInf");
      require(remittance == null || (!hasOtherChildren(remittance,"Ustrd") && count(remittance,"Ustrd") <= 1),
          "Strukturierter oder mehrteiliger Verwendungszweck kann hier nicht ersetzt werden");
    }
    if (changes.containsKey("amount"))
      require(child(transaction,"RmtInf/Strd") == null && child(transaction,"Tax") == null &&
          child(transaction,"RgltryRptg") == null,
          "Betrag hat zusaetzliche Belegdaten; Aenderung hier nicht sicher moeglich");

    for (Map.Entry<String,String[]> entry : changes.entrySet())
    {
      String key = entry.getKey();
      String value = entry.getValue()[1];
      if ("name".equals(key)) set(required(transaction,"Cdtr"),"Nm",value);
      else if ("iban".equals(key)) set(required(transaction,"CdtrAcct/Id"),"IBAN",value);
      else if ("bic".equals(key)) setBic(value);
      else if ("usage".equals(key)) setUsage(value);
      else if ("amount".equals(key))
      {
        set(required(transaction,"Amt"),"InstdAmt",value);
        if (child(header,"CtrlSum") != null) set(header,"CtrlSum",value);
        if (child(payment,"CtrlSum") != null) set(payment,"CtrlSum",value);
      }
      else if ("date".equals(key))
      {
        Element execution = required(payment,"ReqdExctnDt");
        Element day = child(execution,"Dt");
        if (day == null) day = execution;
        ZoneOffset offset = DateTimeFormatter.ISO_DATE.parse(day.getTextContent().trim()).query(TemporalQueries.offset());
        day.setTextContent(value + (offset == null ? "" : offset.getId()));
      }
    }
    checkPayment();
  }

  Map<String,String> values()
  {
    Map<String,String> values = new LinkedHashMap<String,String>();
    values.put("name",text(transaction,"Cdtr/Nm"));
    values.put("iban",text(transaction,"CdtrAcct/Id/IBAN"));
    values.put("bic",bic(transaction,"CdtrAgt"));
    // Dieselbe Darstellung wie der HBCI4Java-Parser verwenden, sonst wuerden
    // mehrere Ustrd-Zeilen schon ohne bankaenderung einen Konflikt erzeugen.
    // Die einzelnen Texte/Strd bleiben unabhaengig davon im DOM erhalten.
    values.put("usage",usage(child(transaction,"RmtInf")));
    values.put("amount",decimal(text(transaction,"Amt/InstdAmt")).stripTrailingZeros().toPlainString());
    Element execution = required(payment,"ReqdExctnDt");
    String day = child(execution,"Dt") != null ? text(execution,"Dt") : execution.getTextContent();
    values.put("date",LocalDate.parse(day.trim(),DateTimeFormatter.ISO_DATE).toString());
    values.put("endtoendid",text(transaction,"PmtId/EndToEndId"));
    values.put("pmtinfid",text(payment,"PmtInfId"));
    values.put("purposecode",text(transaction,"Purp/Cd"));
    return values;
  }

  void checkAccount(String iban)
  {
    require(Objects.equals(iban,text(payment,"DbtrAcct/Id/IBAN")),"Abweichendes Auftraggeberkonto");
  }

  String descriptor(String descriptor)
  {
    // Bei Aenderungen muss das Schema des abgerufenen Auftrags erhalten bleiben.
    // Den ausgehenden Deskriptor deshalb aus dem bereits XSD-geprueften XML
    // ableiten, auch wenn die Bank einen widerspruechlichen Deskriptor liefert.
    if (descriptor != null && !descriptor.trim().isEmpty())
    {
      try
      {
        SepaVersion reported = SepaVersion.byURN(descriptor);
        if (!SepaVersion.byURN(namespace).equals(reported))
          Logger.warn("SEPA-Terminzahlung: Abweichender SEPA-Deskriptor (" +
              reported.getType() + ", " + reported.getMajor() + "." + reported.getMinor() +
              "); verwende geprueftes XML-Schema " + namespace);
      }
      catch (IllegalArgumentException e)
      {
        // Den ungeprueften Banktext nicht loggen; er kann beliebige Daten enthalten.
        Logger.warn("SEPA-Terminzahlung: Unbekannter SEPA-Deskriptor; verwende geprueftes XML-Schema " + namespace);
      }
    }
    return namespace;
  }

  String serialize() throws Exception
  {
    validate();
    TransformerFactory factory = TransformerFactory.newInstance();
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET,"");
    Transformer transformer = factory.newTransformer();
    transformer.setOutputProperty(OutputKeys.ENCODING,"UTF-8");
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    transformer.transform(new DOMSource(document),new StreamResult(output));
    return new String(output.toByteArray(),StandardCharsets.ISO_8859_1);
  }

  String sourceName() { return text(payment,"Dbtr/Nm"); }
  String sourceBic() { return bic(payment,"DbtrAgt"); }
  String messageId() { return text(header,"MsgId"); }

  private void checkPayment()
  {
    require("TRF".equals(text(payment,"PmtMtd")) && decimal(text(header,"NbOfTxs")).compareTo(BigDecimal.ONE) == 0,
        "Keine einzelne SEPA-Ueberweisung");
    String count = text(payment,"NbOfTxs");
    require(count == null || decimal(count).compareTo(BigDecimal.ONE) == 0,"Abweichende Anzahl Zahlungen");
    optional(payment,"PmtTpInf/SvcLvl/Cd","SEPA");
    optional(transaction,"PmtTpInf/SvcLvl/Cd","SEPA");
    optional(payment,"ChrgBr","SLEV");
    optional(transaction,"ChrgBr","SLEV");
    Element amount = required(transaction,"Amt/InstdAmt");
    require("EUR".equals(amount.getAttribute("Ccy")) && decimal(amount.getTextContent()).signum() > 0 &&
        decimal(amount.getTextContent()).stripTrailingZeros().scale() <= 2,
        "Keine positive EUR-Zahlung");
    Element execution = required(payment,"ReqdExctnDt");
    require(child(execution,"Dt") != null || !hasOtherChildren(execution),
        "Nicht unterstuetzte Ausfuehrungstermin-Variante");
    for (Element parent : new Element[]{header,payment})
    {
      String sum = text(parent,"CtrlSum");
      require(sum == null || decimal(sum).compareTo(decimal(amount.getTextContent())) == 0,
          "Abweichende Kontrollsumme");
    }
    require(text(payment,"Dbtr/Nm") != null && text(payment,"DbtrAcct/Id/IBAN") != null,
        "Auftraggeberdaten fehlen");
  }

  private void validate() throws Exception
  {
    SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
    factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");
    factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
    javax.xml.validation.Validator validator = factory.newSchema(schema).newValidator();
    validator.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");
    validator.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
    validator.validate(new DOMSource(document));
  }

  private void setBic(String value)
  {
    Element agent = child(transaction,"CdtrAgt");
    if (agent != null)
    {
      Element institution = required(agent,"FinInstnId");
      require(!hasOtherChildren(agent,"FinInstnId") &&
          !hasOtherChildren(institution,"BIC","BICFI"),
          "Empfaengerbank hat zusaetzliche Identifikationsdaten");
      if (value == null)
      {
        transaction.removeChild(agent);
        return;
      }
      set(institution,child(institution,"BIC") != null ? "BIC" :
          child(institution,"BICFI") != null ? "BICFI" : bicElementName(),value);
      return;
    }
    if (value != null)
    {
      agent = element(transaction,"CdtrAgt");
      transaction.insertBefore(agent,required(transaction,"Cdtr"));
      Element institution = element(agent,"FinInstnId");
      agent.appendChild(institution);
      set(institution,bicElementName(),value);
    }
  }

  private String bicElementName()
  {
    return namespace.endsWith(".001.09") || namespace.endsWith(".001.11") ? "BICFI" : "BIC";
  }

  private void setUsage(String value)
  {
    Element remittance = child(transaction,"RmtInf");
    if (value == null)
    {
      if (remittance != null) transaction.removeChild(remittance);
      return;
    }
    if (remittance == null)
    {
      remittance = element(transaction,"RmtInf");
      insertBefore(transaction,remittance,"SplmtryData");
    }
    set(remittance,"Ustrd",value);
  }

  private static void insertBefore(Element parent, Element element, String... following)
  {
    for (String name : following)
    {
      Element next = child(parent,name);
      if (next != null)
      {
        parent.insertBefore(element,next);
        return;
      }
    }
    parent.appendChild(element);
  }

  private static void set(Element parent, String name, String value)
  {
    Element element = child(parent,name);
    if (element == null)
    {
      element = element(parent,name);
      parent.appendChild(element);
    }
    element.setTextContent(value);
  }

  private static Element element(Element parent, String name)
  {
    String prefix = parent.getPrefix();
    return parent.getOwnerDocument().createElementNS(parent.getNamespaceURI(),
        prefix == null || prefix.isEmpty() ? name : prefix + ":" + name);
  }

  private String bic(Element parent, String agent)
  {
    String bic = text(parent,agent + "/FinInstnId/BIC");
    return bic != null ? bic : text(parent,agent + "/FinInstnId/BICFI");
  }

  private static Element child(Element parent, String path)
  {
    if (parent == null) return null;
    for (String name : path.split("/"))
    {
      Element found = null;
      for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
        if (node instanceof Element && name.equals(node.getLocalName()) &&
            Objects.equals(parent.getNamespaceURI(),node.getNamespaceURI()))
        {
          require(found == null,"Mehrdeutiges XML-Feld: " + name);
          found = (Element)node;
        }
      if (found == null) return null;
      parent = found;
    }
    return parent;
  }

  private static Element required(Element parent, String path)
  {
    Element value = child(parent,path);
    require(value != null,"XML-Feld fehlt: " + path);
    return value;
  }

  private static String text(Element parent, String path)
  {
    Element value = child(parent,path);
    return value == null ? null : value.getTextContent();
  }

  private static String usage(Element parent)
  {
    if (parent == null) return null;
    List<String> texts = new ArrayList<String>();
    for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
      if (node instanceof Element && "Ustrd".equals(node.getLocalName()) &&
          Objects.equals(parent.getNamespaceURI(),node.getNamespaceURI()))
        texts.add(node.getTextContent());
    return StringUtil.join(texts,System.getProperty("line.separator"));
  }

  private static int count(Element parent, String name)
  {
    int count = 0;
    for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
      if (node instanceof Element && name.equals(node.getLocalName())) count++;
    return count;
  }

  private static boolean hasOtherChildren(Element parent, String... allowed)
  {
    java.util.List<String> names = java.util.Arrays.asList(allowed);
    for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
      if (node instanceof Element && !names.contains(node.getLocalName())) return true;
    return false;
  }

  private static void optional(Element parent, String path, String expected)
  {
    String value = text(parent,path);
    require(value == null || expected.equals(value),"Nicht unterstuetzte SEPA-Belegung: " + path);
  }

  private static String amount(Number value)
  {
    return value == null ? null : BigDecimal.valueOf(value.doubleValue()).stripTrailingZeros().toPlainString();
  }

  private static BigDecimal decimal(String value) { return new BigDecimal(value.trim()); }

  private static String date(java.util.Date value)
  {
    return value == null ? null : new Date(value.getTime()).toString();
  }

  private static String normalize(String value) { return value == null || value.isEmpty() ? null : value; }
  private static void require(boolean valid, String reason)
  {
    if (!valid) throw new IllegalArgumentException(reason);
  }
}
