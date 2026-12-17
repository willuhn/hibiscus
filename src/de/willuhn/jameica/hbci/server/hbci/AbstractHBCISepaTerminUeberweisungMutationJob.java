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

/** Gemeinsame Vorbereitung auf Basis eines unmittelbar zuvor abgerufenen Auftrags. */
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
    if (konto == null || blank(konto.getIban()) || blank(orderID) || "9999999999".equals(orderID) ||
        !orderID.equals(auftrag.getAttribute("bank_orderid")) ||
        !konto.getIban().equals(auftrag.getAttribute("srciban")))
      throw new ApplicationException(i18n.tr("Bankauftrag ist nicht eindeutig zuordenbar"));
    if (!delete && (auftrag.getZweck2() != null || auftrag.getWeitereVerwendungszwecke().length != 0))
      throw new ApplicationException(i18n.tr("Mehrteiliger Verwendungszweck kann hier nicht geaendert werden"));
    Map<String,String> displayed = SepaTerminPain.displayed(auftrag);
    this.expected = delete ? displayed : SepaTerminPain.baseline(auftrag);
    this.changes = delete ? null : SepaTerminPain.changes(expected,displayed);
  }

  final void prepare(String xml, String descriptor) throws RemoteException, ApplicationException
  {
    String account = konto.getIban();
    final SepaTerminPain document;
    try
    {
      document = SepaTerminPain.parse(xml);
      document.checkAccount(account);
      this.descriptor = document.descriptor(descriptor);
      document.checkUnchanged(expected);
      if (!delete)
        document.apply(changes);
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
    org.kapott.hbci.structures.Konto src = Converter.HibiscusKonto2HBCIKonto(konto);
    src.name = document.sourceName();
    if (!blank(document.sourceBic()))
      src.bic = document.sourceBic();
    org.kapott.hbci.structures.Konto dst = new org.kapott.hbci.structures.Konto();
    dst.name = values.get("name");
    dst.iban = values.get("iban");
    dst.bic = values.get("bic");
    executionDate = Date.valueOf(values.get("date"));
    setJobParam("orderid",orderID);
    setJobParam("src",src);
    setJobParam("dst",dst);
    setJobParam("btg",Double.parseDouble(values.get("amount")),"EUR");
    setJobParam("date",executionDate);
    optional("usage",values.get("usage"));
    optional("sepaid",document.messageId());
    optional("pmtinfid",values.get("pmtinfid"));
    optional("endtoendid",values.get("endtoendid"));
    optional("purposecode",values.get("purposecode"));
  }

  @Override
  public HBCIJob createJob(HBCIHandler handler) throws ApplicationException
  {
    if (pain == null || descriptor == null)
      throw new ApplicationException(i18n.tr("Frischer Bankbestand fehlt; Auftrag nicht gesendet"));
    /*
     * AbstractSEPAGV.verifyConstraints() ruft immer createSEPAFromParams() auf:
     * blosses Setzen von _sepapain wuerde wieder ueberschrieben. Nur diesen
     * Generator ersetzen, damit unbekannte XML-Felder erhalten bleiben.
     * High-Level-Validierung, FinTS-Segment, TAN und Ergebnisse bleiben bei
     * HBCI4Java. Keine Low-Level-Jobs und keine Reflexion verwenden.
     */
    if (delete)
      return new GVTermUebSEPADel(handler)
      {
        protected void createSEPAFromParams()
        {
          setParam("_sepadescriptor",descriptor);
          setParam("_sepapain","B" + pain);
        }
      };
    return new GVTermUebSEPAEdit(handler)
    {
      protected void createSEPAFromParams()
      {
        setParam("_sepadescriptor",descriptor);
        setParam("_sepapain","B" + pain);
      }
    };
  }

  protected HibiscusDBObject getContext() { return auftrag; }
  private static boolean blank(String s) { return s == null || s.trim().isEmpty(); }
  private void optional(String name, String value)
  {
    if (!blank(value)) setJobParam(name,value);
  }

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
