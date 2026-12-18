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

import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.server.SepaTerminUeberweisungImpl;
import de.willuhn.jameica.system.Application;
import de.willuhn.logging.Logger;
import de.willuhn.util.I18N;

/**
 * Bearbeitet nur explizit geaenderte Felder im Bankdokument. Anders als beim
 * Neuaufbau bleiben dabei auch Zahlungsdaten erhalten, die unsere Maske und
 * der HBCI4Java-Generator nicht abbilden (z.B. InstrId, Adressen, Strd).
 */
final class SepaTerminPain
{
  private static final int MAX_STORED_USAGE_LENGTH = 140;
  private static final I18N i18n = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N();

  private final Document document;
  private final String namespace;
  private final Element header;
  private final Element payment;
  private final Element transaction;
  private final URL schema;

  /**
   * Uebernimmt und prueft ein PAIN-Dokument.
   * @param document das Bankdokument.
   * @throws Exception wenn das Dokument nicht verarbeitet werden kann.
   */
  private SepaTerminPain(Document document) throws Exception
  {
    this.document = document;
    this.namespace = document.getDocumentElement().getNamespaceURI();
    require(this.namespace != null && this.namespace.startsWith("urn:iso:std:iso:20022:tech:xsd:pain.001."),
        i18n.tr("Unbekanntes PAIN-Schema"));
    SepaVersion version = SepaVersion.byURN(this.namespace);
    this.schema = SepaTerminPain.class.getResource("/" + version.getFile());
    require(this.schema != null,i18n.tr("PAIN-Schema ist lokal nicht vorhanden"));
    this.validate();
    Element initiation = required(document.getDocumentElement(),"CstmrCdtTrfInitn");
    this.header = required(initiation,"GrpHdr");
    this.payment = required(initiation,"PmtInf");
    this.transaction = required(this.payment,"CdtTrfTxInf");
    this.checkPayment();
  }

  /**
   * Liest und prueft das von HBCI4Java gelieferte PAIN-Dokument.
   * @param xml das Dokument als Binaerstring.
   * @return das gepruefte Dokument.
   * @throws Exception wenn das Dokument nicht verarbeitet werden kann.
   */
  static SepaTerminPain parse(String xml) throws Exception
  {
    require(xml != null,i18n.tr("PAIN-Dokument fehlt"));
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
      public void error(SAXParseException e) throws SAXParseException
      {
        throw e;
      }

      public void fatalError(SAXParseException e) throws SAXParseException
      {
        throw e;
      }
    });
    // HBCI4Java liefert XML als Binaerstring, nicht als bereits dekodierten Text.
    return new SepaTerminPain(builder.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.ISO_8859_1))));
  }

  /**
   * Uebernimmt Vergleichswerte und, soweit auswertbar, XML-Zusatzdaten aus dem Bankauftrag.
   * @param xml das PAIN-Dokument als Binaerstring.
   * @param target die abgerufene Terminzahlung.
   * @param konto das Auftraggeberkonto.
   * @throws RemoteException bei einem Zugriffsfehler.
   */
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
   * @param order die abgerufene Terminzahlung.
   * @return die beim Abruf gespeicherten Vergleichswerte.
   * @throws RemoteException bei einem Zugriffsfehler.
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

  /**
   * Ermittelt die aktuell angezeigten Eingabewerte.
   * @param order die Terminzahlung.
   * @return die Eingabewerte.
   * @throws RemoteException bei einem Zugriffsfehler.
   */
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

  /**
   * Ermittelt die geaenderten Eingabewerte.
   * @param before die urspruenglichen Werte.
   * @param after die aktuellen Werte.
   * @return die geaenderten Felder mit altem und neuem Wert.
   */
  static Map<String,String[]> changes(Map<String,String> before, Map<String,String> after)
  {
    Map<String,String[]> changes = new LinkedHashMap<String,String[]>();
    for (String key : before.keySet())
    {
      if (!Objects.equals(normalize(before.get(key)),normalize(after.get(key))))
        changes.put(key,new String[]{normalize(before.get(key)),normalize(after.get(key))});
    }
    return changes;
  }

  /**
   * Prueft, ob die angezeigten Werte noch dem Bankdokument entsprechen.
   * @param expected die beim Abruf gespeicherten Werte.
   */
  void checkUnchanged(Map<String,String> expected)
  {
    Map<String,String> current = this.values();
    // Auch beim Loeschen keine andere als die angezeigte Zahlung bestaetigen.
    // Das gilt fuer alle Eingabefelder, nicht nur fuer vom Nutzer geaenderte.
    for (String key : expected.keySet())
    {
      require(Objects.equals(normalize(current.get(key)),normalize(expected.get(key))),
          i18n.tr("Bankauftrag wurde zwischenzeitlich geaendert ({0}); bitte Bestand neu laden",fieldName(key)));
    }
  }

  /**
   * Uebertraegt geaenderte Eingabewerte in das gepruefte Bankdokument.
   * @param changes die Felder mit altem und neuem Wert.
   */
  void apply(Map<String,String[]> changes)
  {
    Map<String,String> current = this.values();
    for (Map.Entry<String,String[]> entry : changes.entrySet())
    {
      String[] change = entry.getValue();
      String bank = normalize(current.get(entry.getKey()));
      require(Objects.equals(bank,change[0]),
          i18n.tr("Bankauftrag wurde zwischenzeitlich geaendert ({0}); bitte Bestand neu laden",fieldName(entry.getKey())));
    }
    // Abhaengige, nicht editierbare Informationen nicht stillschweigend
    // entwerten: eine neue IBAN mit der alten Glaeubigeridentitaet waere falsch.
    if (changes.containsKey("name") || changes.containsKey("iban"))
    {
      Element creditor = required(this.transaction,"Cdtr");
      require(!hasOtherChildren(creditor,"Nm") && child(this.transaction,"UltmtCdtr") == null &&
          child(this.transaction,"RltdRmtInf") == null && child(this.transaction,"RmtInf/Strd") == null,
          i18n.tr("Empfaenger hat zusaetzliche Identitaets- oder Referenzdaten; Aenderung hier nicht sicher moeglich"));
    }
    if (changes.containsKey("usage"))
    {
      Element remittance = child(this.transaction,"RmtInf");
      require(remittance == null || (!hasOtherChildren(remittance,"Ustrd") && count(remittance,"Ustrd") <= 1),
          i18n.tr("Strukturierter oder mehrteiliger Verwendungszweck kann hier nicht ersetzt werden"));
    }
    if (changes.containsKey("amount"))
      require(child(this.transaction,"RmtInf/Strd") == null && child(this.transaction,"Tax") == null &&
          child(this.transaction,"RgltryRptg") == null,
          i18n.tr("Betrag hat zusaetzliche Belegdaten; Aenderung hier nicht sicher moeglich"));

    for (Map.Entry<String,String[]> entry : changes.entrySet())
    {
      String key = entry.getKey();
      String value = entry.getValue()[1];
      if ("name".equals(key))
        set(required(this.transaction,"Cdtr"),"Nm",value);
      else if ("iban".equals(key))
        set(required(this.transaction,"CdtrAcct/Id"),"IBAN",value);
      else if ("bic".equals(key))
        this.setBic(value);
      else if ("usage".equals(key))
        this.setUsage(value);
      else if ("amount".equals(key))
      {
        set(required(this.transaction,"Amt"),"InstdAmt",value);
        if (child(this.header,"CtrlSum") != null)
          set(this.header,"CtrlSum",value);
        if (child(this.payment,"CtrlSum") != null)
          set(this.payment,"CtrlSum",value);
      }
      else if ("date".equals(key))
      {
        Element execution = required(this.payment,"ReqdExctnDt");
        Element day = child(execution,"Dt");
        if (day == null)
          day = execution;
        ZoneOffset offset = DateTimeFormatter.ISO_DATE.parse(day.getTextContent().trim()).query(TemporalQueries.offset());
        day.setTextContent(value + (offset == null ? "" : offset.getId()));
      }
    }
    this.checkPayment();
  }

  /**
   * Liest die Vergleichswerte und Zusatzkennungen aus dem Bankdokument.
   * @return die Werte des Auftrags.
   */
  Map<String,String> values()
  {
    Map<String,String> values = new LinkedHashMap<String,String>();
    values.put("name",text(this.transaction,"Cdtr/Nm"));
    values.put("iban",text(this.transaction,"CdtrAcct/Id/IBAN"));
    values.put("bic",this.bic(this.transaction,"CdtrAgt"));
    // Dieselbe Darstellung wie der HBCI4Java-Parser verwenden, sonst wuerden
    // mehrere Ustrd-Zeilen schon ohne Bankaenderung einen Konflikt erzeugen.
    // Die einzelnen Texte/Strd bleiben unabhaengig davon im DOM erhalten.
    values.put("usage",usage(child(this.transaction,"RmtInf")));
    values.put("amount",decimal(text(this.transaction,"Amt/InstdAmt")).stripTrailingZeros().toPlainString());
    Element execution = required(this.payment,"ReqdExctnDt");
    String day = child(execution,"Dt") != null ? text(execution,"Dt") : execution.getTextContent();
    values.put("date",LocalDate.parse(day.trim(),DateTimeFormatter.ISO_DATE).toString());
    values.put("endtoendid",text(this.transaction,"PmtId/EndToEndId"));
    values.put("pmtinfid",text(this.payment,"PmtInfId"));
    values.put("purposecode",text(this.transaction,"Purp/Cd"));
    return values;
  }

  /**
   * Prueft das Auftraggeberkonto des Bankdokuments.
   * @param iban die erwartete IBAN.
   */
  void checkAccount(String iban)
  {
    require(Objects.equals(iban,text(this.payment,"DbtrAcct/Id/IBAN")),i18n.tr("Abweichendes Auftraggeberkonto"));
  }

  /**
   * Ermittelt den Deskriptor fuer das ausgehende Dokument.
   * @param descriptor der von der Bank gemeldete Deskriptor.
   * @return der Namespace des geprueften Dokuments.
   */
  String descriptor(String descriptor)
  {
    // FinTS verlangt bei Aenderungen das Schema des abgerufenen Auftrags.
    // Bei widerspruechlichem Deskriptor priorisieren wir zur Kompatibilitaet
    // das bereits XSD-gepruefte XML als unsere eigene Entscheidung.
    if (descriptor != null && !descriptor.trim().isEmpty())
    {
      try
      {
        SepaVersion reported = SepaVersion.byURN(descriptor);
        if (!SepaVersion.byURN(this.namespace).equals(reported))
          Logger.warn("SEPA-Terminzahlung: Abweichender SEPA-Deskriptor (" +
              reported.getType() + ", " + reported.getMajor() + "." + reported.getMinor() +
              "); verwende geprueftes XML-Schema " + this.namespace);
      }
      catch (IllegalArgumentException e)
      {
        // Den ungeprueften Banktext nicht loggen; er kann beliebige Daten enthalten.
        Logger.warn("SEPA-Terminzahlung: Unbekannter SEPA-Deskriptor; verwende geprueftes XML-Schema " + this.namespace);
      }
    }
    return this.namespace;
  }

  /**
   * Prueft und serialisiert das Dokument fuer HBCI4Java.
   * @return das Dokument als Binaerstring.
   * @throws Exception wenn das Dokument nicht serialisiert werden kann.
   */
  String serialize() throws Exception
  {
    this.validate();
    TransformerFactory factory = TransformerFactory.newInstance();
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET,"");
    Transformer transformer = factory.newTransformer();
    transformer.setOutputProperty(OutputKeys.ENCODING,"UTF-8");
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    transformer.transform(new DOMSource(this.document),new StreamResult(output));
    return new String(output.toByteArray(),StandardCharsets.ISO_8859_1);
  }

  /**
   * @return der Name des Auftraggebers.
   */
  String sourceName()
  {
    return text(this.payment,"Dbtr/Nm");
  }

  /**
   * @return der BIC der Auftraggeberbank.
   */
  String sourceBic()
  {
    return this.bic(this.payment,"DbtrAgt");
  }

  /**
   * @return die Nachrichtenkennung des Bankdokuments.
   */
  String messageId()
  {
    return text(this.header,"MsgId");
  }

  /**
   * Prueft, ob das Dokument eine unterstuetzte einzelne SEPA-Zahlung enthaelt.
   */
  private void checkPayment()
  {
    require("TRF".equals(text(this.payment,"PmtMtd")) && decimal(text(this.header,"NbOfTxs")).compareTo(BigDecimal.ONE) == 0,
        i18n.tr("Keine einzelne SEPA-Ueberweisung"));
    String count = text(this.payment,"NbOfTxs");
    require(count == null || decimal(count).compareTo(BigDecimal.ONE) == 0,i18n.tr("Abweichende Anzahl Zahlungen"));
    optional(this.payment,"PmtTpInf/SvcLvl/Cd","SEPA");
    optional(this.transaction,"PmtTpInf/SvcLvl/Cd","SEPA");
    optional(this.payment,"ChrgBr","SLEV");
    optional(this.transaction,"ChrgBr","SLEV");
    Element amount = required(this.transaction,"Amt/InstdAmt");
    require("EUR".equals(amount.getAttribute("Ccy")) && decimal(amount.getTextContent()).signum() > 0 &&
        decimal(amount.getTextContent()).stripTrailingZeros().scale() <= 2,
        i18n.tr("Keine positive EUR-Zahlung"));
    Element execution = required(this.payment,"ReqdExctnDt");
    require(child(execution,"Dt") != null || !hasOtherChildren(execution),
        i18n.tr("Nicht unterstuetzte Ausfuehrungstermin-Variante"));
    for (Element parent : new Element[]{this.header,this.payment})
    {
      String sum = text(parent,"CtrlSum");
      require(sum == null || decimal(sum).compareTo(decimal(amount.getTextContent())) == 0,
          i18n.tr("Abweichende Kontrollsumme"));
    }
    require(text(this.payment,"Dbtr/Nm") != null && text(this.payment,"DbtrAcct/Id/IBAN") != null,
        i18n.tr("Auftraggeberdaten fehlen"));
  }

  /**
   * Validiert das Dokument gegen das lokal vorhandene Schema.
   * @throws Exception bei einem Validierungsfehler.
   */
  private void validate() throws Exception
  {
    SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
    factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");
    factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
    javax.xml.validation.Validator validator = factory.newSchema(this.schema).newValidator();
    validator.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");
    validator.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
    validator.validate(new DOMSource(this.document));
  }

  /**
   * Aendert die Empfaengerbank, sofern keine weiteren Identifikationsdaten verloren gehen.
   * @param value der neue BIC oder null zum Entfernen.
   */
  private void setBic(String value)
  {
    Element agent = child(this.transaction,"CdtrAgt");
    if (agent != null)
    {
      Element institution = required(agent,"FinInstnId");
      require(!hasOtherChildren(agent,"FinInstnId") &&
          !hasOtherChildren(institution,"BIC","BICFI"),
          i18n.tr("Empfaengerbank hat zusaetzliche Identifikationsdaten"));
      if (value == null)
      {
        this.transaction.removeChild(agent);
        return;
      }
      set(institution,child(institution,"BIC") != null ? "BIC" :
          child(institution,"BICFI") != null ? "BICFI" : this.bicElementName(),value);
      return;
    }
    if (value != null)
    {
      agent = element(this.transaction,"CdtrAgt");
      this.transaction.insertBefore(agent,required(this.transaction,"Cdtr"));
      Element institution = element(agent,"FinInstnId");
      agent.appendChild(institution);
      set(institution,this.bicElementName(),value);
    }
  }

  /**
   * @return der zum Schema passende Elementname fuer den BIC.
   */
  private String bicElementName()
  {
    return this.namespace.endsWith(".001.09") || this.namespace.endsWith(".001.11") ? "BICFI" : "BIC";
  }

  /**
   * Ersetzt oder entfernt den unstrukturierten Verwendungszweck.
   * @param value der neue Verwendungszweck oder null zum Entfernen.
   */
  private void setUsage(String value)
  {
    Element remittance = child(this.transaction,"RmtInf");
    if (value == null)
    {
      if (remittance != null)
        this.transaction.removeChild(remittance);
      return;
    }
    if (remittance == null)
    {
      remittance = element(this.transaction,"RmtInf");
      insertBefore(this.transaction,remittance,"SplmtryData");
    }
    set(remittance,"Ustrd",value);
  }

  /**
   * Fuegt ein Element vor dem ersten vorhandenen Folgeelement oder am Ende ein.
   * @param parent das Elternelement.
   * @param element das einzufuegende Element.
   * @param following die moeglichen Folgeelemente in Suchreihenfolge.
   */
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

  /**
   * Setzt den Text eines Kindelements und legt es bei Bedarf an.
   * @param parent das Elternelement.
   * @param name der Elementname.
   * @param value der Textinhalt.
   */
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

  /**
   * Erstellt ein Element im Namespace des Elternelements.
   * @param parent das Elternelement.
   * @param name der lokale Elementname.
   * @return das neue Element.
   */
  private static Element element(Element parent, String name)
  {
    String prefix = parent.getPrefix();
    return parent.getOwnerDocument().createElementNS(parent.getNamespaceURI(),
        prefix == null || prefix.isEmpty() ? name : prefix + ":" + name);
  }

  /**
   * Liest den BIC einer Bankverbindung unabhaengig vom Elementnamen der PAIN-Version.
   * @param parent das Elternelement.
   * @param agent der Pfad zur Bankverbindung.
   * @return der BIC oder null.
   */
  private String bic(Element parent, String agent)
  {
    String bic = text(parent,agent + "/FinInstnId/BIC");
    return bic != null ? bic : text(parent,agent + "/FinInstnId/BICFI");
  }

  /**
   * Sucht ein eindeutiges Element im Namespace des jeweiligen Elternelements.
   * @param parent das Ausgangselement.
   * @param path der durch Schraegstriche getrennte Pfad.
   * @return das Element oder null, falls es fehlt.
   */
  private static Element child(Element parent, String path)
  {
    if (parent == null)
      return null;
    for (String name : path.split("/"))
    {
      Element found = null;
      for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
      {
        if (node instanceof Element && name.equals(node.getLocalName()) &&
            Objects.equals(parent.getNamespaceURI(),node.getNamespaceURI()))
        {
          require(found == null,i18n.tr("Mehrdeutiges XML-Feld: {0}",name));
          found = (Element)node;
        }
      }
      if (found == null)
        return null;
      parent = found;
    }
    return parent;
  }

  /**
   * Sucht ein erforderliches Element.
   * @param parent das Ausgangselement.
   * @param path der Pfad zum Element.
   * @return das gefundene Element.
   */
  private static Element required(Element parent, String path)
  {
    Element value = child(parent,path);
    require(value != null,i18n.tr("XML-Feld fehlt: {0}",path));
    return value;
  }

  /**
   * Liest den Text eines optionalen Elements.
   * @param parent das Ausgangselement.
   * @param path der Pfad zum Element.
   * @return der Text oder null, falls das Element fehlt.
   */
  private static String text(Element parent, String path)
  {
    Element value = child(parent,path);
    return value == null ? null : value.getTextContent();
  }

  /**
   * Verbindet die unstrukturierten Verwendungszweckzeilen fuer den Vergleich.
   * @param parent das Verwendungszweckelement.
   * @return der zusammengefasste Text oder null, falls das Element fehlt.
   */
  private static String usage(Element parent)
  {
    if (parent == null)
      return null;
    List<String> texts = new ArrayList<String>();
    for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
    {
      if (node instanceof Element && "Ustrd".equals(node.getLocalName()) &&
          Objects.equals(parent.getNamespaceURI(),node.getNamespaceURI()))
        texts.add(node.getTextContent());
    }
    return limitUsage(StringUtil.join(texts,System.getProperty("line.separator")));
  }

  /**
   * Begrenzt den angezeigten Verwendungszweck auf die Spaltenlaenge.
   * @param usage der zusammengefasste Verwendungszweck.
   * @return der gespeicherte Verwendungszweck.
   */
  static String limitUsage(String usage)
  {
    return usage != null && usage.length() > MAX_STORED_USAGE_LENGTH ?
        usage.substring(0,MAX_STORED_USAGE_LENGTH) : usage;
  }

  /**
   * Zaehlt Kindelemente mit dem angegebenen lokalen Namen.
   * @param parent das Elternelement.
   * @param name der lokale Elementname.
   * @return die Anzahl der Elemente.
   */
  private static int count(Element parent, String name)
  {
    int count = 0;
    for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
    {
      if (node instanceof Element && name.equals(node.getLocalName()))
        count++;
    }
    return count;
  }

  /**
   * Prueft auf Kindelemente ausserhalb der erlaubten Namen.
   * @param parent das Elternelement.
   * @param allowed die erlaubten lokalen Namen.
   * @return true, wenn ein anderes Kindelement vorhanden ist.
   */
  private static boolean hasOtherChildren(Element parent, String... allowed)
  {
    java.util.List<String> names = java.util.Arrays.asList(allowed);
    for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
    {
      if (node instanceof Element && !names.contains(node.getLocalName()))
        return true;
    }
    return false;
  }

  /**
   * Prueft den Wert eines optionalen Elements, sofern es vorhanden ist.
   * @param parent das Ausgangselement.
   * @param path der Pfad zum Element.
   * @param expected der erlaubte Wert.
   */
  private static void optional(Element parent, String path, String expected)
  {
    String value = text(parent,path);
    require(value == null || expected.equals(value),i18n.tr("Nicht unterstuetzte SEPA-Belegung: {0}",path));
  }

  /**
   * Formatiert einen Betrag fuer den Vergleich.
   * @param value der Betrag.
   * @return der formatierte Betrag oder null.
   */
  private static String amount(Number value)
  {
    return value == null ? null : BigDecimal.valueOf(value.doubleValue()).stripTrailingZeros().toPlainString();
  }

  /**
   * Liest einen Dezimalwert aus dem XML.
   * @param value der Textwert.
   * @return der Dezimalwert.
   */
  private static BigDecimal decimal(String value)
  {
    return new BigDecimal(value.trim());
  }

  /**
   * Formatiert einen Termin fuer den Vergleich.
   * @param value der Termin.
   * @return das Datum oder null.
   */
  private static String date(java.util.Date value)
  {
    return value == null ? null : new Date(value.getTime()).toString();
  }

  /**
   * Behandelt leere Werte wie fehlende Werte.
   * @param value der zu normalisierende Wert.
   * @return der Wert oder null.
   */
  private static String normalize(String value)
  {
    return value == null || value.isEmpty() ? null : value;
  }

  /**
   * Liefert die Beschriftung eines Eingabefeldes fuer Konfliktmeldungen.
   * @param key der interne Feldname.
   * @return die uebersetzte Beschriftung oder der technische Name.
   */
  private static String fieldName(String key)
  {
    switch (key)
    {
      case "name":
        return i18n.tr("Empfänger");
      case "iban":
        return i18n.tr("IBAN");
      case "bic":
        return i18n.tr("BIC");
      case "usage":
        return i18n.tr("Verwendungszweck");
      case "amount":
        return i18n.tr("Betrag");
      case "date":
        return i18n.tr("Ausführungstermin");
      default:
        return key;
    }
  }

  /**
   * Bricht bei einer nicht erfuellten Voraussetzung ab.
   * @param valid das Ergebnis der Pruefung.
   * @param reason die Fehlermeldung.
   */
  private static void require(boolean valid, String reason)
  {
    if (!valid)
      throw new IllegalArgumentException(reason);
  }
}
