package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;
import java.sql.Date;
import java.util.Map;

import org.kapott.hbci.GV.HBCIJob;
import org.kapott.hbci.GV.GVTermUebSEPAEdit;
import org.kapott.hbci.GV.GVTermUebSEPADel;
import org.kapott.hbci.GV_Result.HBCIJobResult;
import org.kapott.hbci.manager.HBCIHandler;
import org.kapott.hbci.status.HBCIRetVal;
import org.kapott.hbci.status.HBCIStatus;

import de.willuhn.jameica.hbci.rmi.HibiscusDBObject;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.server.Converter;
import de.willuhn.logging.Logger;
import de.willuhn.util.ApplicationException;

/**
 * Gemeinsame Vorbereitung auf Basis eines unmittelbar zuvor abgerufenen Auftrags.
 */
abstract class AbstractHBCISepaTerminUeberweisungMutationJob extends AbstractHBCIJob
{
  protected final SepaTerminUeberweisung auftrag;
  protected final Konto konto;
  protected final String orderID;
  protected Date executionDate;
  final boolean delete;
  private final Map<String,String> expected;
  private final Map<String,String[]> changes;
  private String pain;
  private String descriptor;

  /**
   * ct.
   * @param auftrag der zu aendernde oder zu loeschende Auftrag.
   * @param delete true, wenn der Auftrag geloescht werden soll.
   * @throws RemoteException
   * @throws ApplicationException
   */
  AbstractHBCISepaTerminUeberweisungMutationJob(SepaTerminUeberweisung auftrag, boolean delete)
      throws RemoteException, ApplicationException
  {
    if (auftrag == null || auftrag.isNewObject() ||
        Integer.valueOf(1).equals(auftrag.getAttribute("uncertain")) ||
        (delete ? !auftrag.canDelete() : !auftrag.canChange()))
      throw new ApplicationException(i18n.tr("Bankberechtigung oder eindeutige Auftragszuordnung fehlen"));
    this.auftrag = auftrag;
    this.konto = auftrag.getKonto();
    this.orderID = auftrag.getOrderID();
    this.delete = delete;
    if (this.konto == null || blank(this.konto.getIban()) || blank(this.orderID) || "9999999999".equals(this.orderID) ||
        !this.orderID.equals(auftrag.getAttribute("bank_orderid")) ||
        !this.konto.getIban().equals(auftrag.getAttribute("srciban")))
      throw new ApplicationException(i18n.tr("Bankauftrag ist nicht eindeutig zuordenbar"));
    if (!delete && (auftrag.getZweck2() != null || auftrag.getWeitereVerwendungszwecke().length != 0))
      throw new ApplicationException(i18n.tr("Mehrteiliger Verwendungszweck kann hier nicht geaendert werden"));
    Map<String,String> displayed = SepaTerminPain.displayed(auftrag);
    this.expected = delete ? displayed : SepaTerminPain.baseline(auftrag);
    this.changes = delete ? null : SepaTerminPain.changes(this.expected,displayed);
  }

  /**
   * Prueft den frischen Bankauftrag und bereitet dessen PAIN-Dokument vor.
   * @param xml das unmittelbar zuvor abgerufene PAIN-Dokument.
   * @param descriptor der von der Bank gemeldete SEPA-Deskriptor.
   * @throws RemoteException
   * @throws ApplicationException
   */
  final void prepare(String xml, String descriptor) throws RemoteException, ApplicationException
  {
    String account = this.konto.getIban();
    final SepaTerminPain document;
    try
    {
      document = SepaTerminPain.parse(xml);
      document.checkAccount(account);
      this.descriptor = document.descriptor(descriptor);
      document.checkUnchanged(this.expected);
      if (!this.delete)
        document.apply(this.changes);
      // Nur fuer diesen Vorgang im Speicher halten; keine XML-Spalte und kein
      // veraltetes Datenbankdokument als Grundlage einer spaeteren Aenderung.
      this.pain = document.serialize();
    }
    catch (IllegalArgumentException e)
    {
      // Eigene fachliche Fehler enthalten nur Feldnamen, keine Zahlungsdaten.
      throw new ApplicationException(e.getMessage());
    }
    catch (Exception e)
    {
      Logger.warn("SEPA-Terminzahlung: XML-Vorbereitung fehlgeschlagen (" + e.getClass().getSimpleName() + ")");
      throw new ApplicationException(i18n.tr("PAIN-Dokument konnte nicht sicher geprueft werden; Auftrag nicht gesendet"));
    }

    Map<String,String> values = document.values();
    org.kapott.hbci.structures.Konto src = Converter.HibiscusKonto2HBCIKonto(this.konto);
    src.name = document.sourceName();
    if (!blank(document.sourceBic()))
      src.bic = document.sourceBic();
    org.kapott.hbci.structures.Konto dst = new org.kapott.hbci.structures.Konto();
    dst.name = values.get("name");
    dst.iban = values.get("iban");
    dst.bic = values.get("bic");
    this.executionDate = Date.valueOf(values.get("date"));
    setJobParam("orderid",this.orderID);
    setJobParam("src",src);
    setJobParam("dst",dst);
    setJobParam("btg",Double.parseDouble(values.get("amount")),"EUR");
    setJobParam("date",this.executionDate);
    this.optional("usage",values.get("usage"));
    this.optional("sepaid",document.messageId());
    this.optional("pmtinfid",values.get("pmtinfid"));
    this.optional("endtoendid",values.get("endtoendid"));
    this.optional("purposecode",values.get("purposecode"));
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#createJob(org.kapott.hbci.manager.HBCIHandler)
   */
  @Override
  public HBCIJob createJob(HBCIHandler handler) throws ApplicationException
  {
    if (this.pain == null || this.descriptor == null)
      throw new ApplicationException(i18n.tr("Frischer Bankbestand fehlt; Auftrag nicht gesendet"));
    /*
     * AbstractSEPAGV.verifyConstraints() ruft immer createSEPAFromParams() auf:
     * blosses Setzen von _sepapain wuerde wieder ueberschrieben. Nur diesen
     * Generator ersetzen, damit unbekannte XML-Felder erhalten bleiben.
     * High-Level-Validierung, FinTS-Segment, TAN und Ergebnisse bleiben bei
     * HBCI4Java. Keine Low-Level-Jobs und keine Reflexion verwenden.
     */
    if (this.delete)
      return new GVTermUebSEPADel(handler)
      {
        @Override
        protected void createSEPAFromParams()
        {
          setParam("_sepadescriptor",descriptor);
          setParam("_sepapain","B" + pain);
        }
      };
    return new GVTermUebSEPAEdit(handler)
    {
      @Override
      protected void createSEPAFromParams()
      {
        setParam("_sepadescriptor",descriptor);
        setParam("_sepapain","B" + pain);
      }
    };
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getContext()
   */
  @Override
  protected HibiscusDBObject getContext()
  {
    return this.auftrag;
  }

  /**
   * Prueft, ob ein Pflichtwert fehlt.
   * @param s der zu pruefende Wert.
   * @return true, wenn der Wert leer ist.
   */
  private static boolean blank(String s)
  {
    return s == null || s.trim().isEmpty();
  }

  /**
   * Setzt einen optionalen Parameter nur, wenn er einen Wert enthaelt.
   * @param name der Parametername.
   * @param value der Parameterwert.
   */
  private void optional(String name, String value)
  {
    if (!blank(value))
      setJobParam(name,value);
  }

  /**
   * Prueft, ob die Bank die Aenderung oder Loeschung eindeutig bestaetigt hat.
   * @throws ApplicationException
   */
  protected void requireConfirmation() throws ApplicationException
  {
    HBCIJobResult result = getJobResult();
    if (result == null)
      throw new ApplicationException(i18n.tr("Bank hat den Auftrag nicht eindeutig bestaetigt"));
    HBCIStatus status = result.getJobStatus();
    if (status == null || status.hasErrors() || status.hasExceptions())
      throw new ApplicationException(i18n.tr("Bank hat den Auftrag nicht eindeutig bestaetigt"));
    boolean confirmed = false;
    for (HBCIRetVal val : status.getSuccess())
      if ("0010".equals(val.code) || "0020".equals(val.code))
        confirmed = true;
    if (!confirmed)
      throw new ApplicationException(i18n.tr("Bank hat den Auftrag nicht eindeutig bestaetigt"));
  }
}
