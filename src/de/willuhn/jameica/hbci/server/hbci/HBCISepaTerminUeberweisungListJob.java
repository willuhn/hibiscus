package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.kapott.hbci.GV_Result.GVRTermUebList;
import org.kapott.hbci.GV_Result.GVRTermUebList.Entry;
import org.kapott.hbci.GV_Result.HBCIJobResult;
import org.kapott.hbci.status.HBCIRetVal;
import org.kapott.hbci.status.HBCIStatus;

import de.willuhn.datasource.rmi.DBIterator;
import de.willuhn.jameica.hbci.Settings;
import de.willuhn.jameica.hbci.messaging.ImportMessage;
import de.willuhn.jameica.hbci.messaging.ObjectChangedMessage;
import de.willuhn.jameica.hbci.rmi.AuslandsUeberweisung;
import de.willuhn.jameica.hbci.rmi.HibiscusDBObject;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.server.Converter;
import de.willuhn.jameica.hbci.server.DBPropertyUtil;
import de.willuhn.jameica.system.Application;
import de.willuhn.util.ApplicationException;

/**
 * Job fuer "SEPA-Termin-Ueberweisungen abrufen".
 */
public class HBCISepaTerminUeberweisungListJob extends AbstractHBCIJob
{
  private final Konto konto;

  /**
   * ct.
   * @param konto Konto, fuer das die Termin-Ueberweisungen abgerufen werden.
   * @throws RemoteException
   * @throws ApplicationException
   */
  public HBCISepaTerminUeberweisungListJob(Konto konto) throws RemoteException, ApplicationException
  {
    if (konto == null || konto.isNewObject())
      throw new ApplicationException(i18n.tr("Ein gespeichertes Konto ist erforderlich"));
    this.konto = konto;
    setJobParam("src",Converter.HibiscusKonto2HBCIKonto(konto));
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getIdentifier()
   */
  @Override
  public String getIdentifier()
  {
    return "TermUebSEPAList";
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getName()
   */
  @Override
  public String getName() throws RemoteException
  {
    return i18n.tr("SEPA-Terminzahlungen abrufen: {0}",this.konto.getLongName());
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getContext()
   */
  @Override
  protected HibiscusDBObject getContext()
  {
    return this.konto;
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#markExecuted()
   */
  @Override
  protected void markExecuted() throws RemoteException, ApplicationException
  {
    List<String> prefixes = this.validatedPrefixes();
    Entry[] entries = ((GVRTermUebList) getJobResult()).getEntries();
    Properties raw = getJobResult().getResultData();

    this.reconcile(entries,raw,prefixes);
  }

  /**
   * Prueft, ob die Bankantwort vollstaendig und eindeutig zuordenbar ist.
   * @return die Antwort-Praefixe in der Reihenfolge der Auftraege.
   * @throws ApplicationException
   */
  protected final List<String> validatedPrefixes() throws ApplicationException
  {
    HBCIJobResult result = getJobResult();
    if (!(result instanceof GVRTermUebList) || !result.isOK())
      throw new ApplicationException(i18n.tr("Abruf der SEPA-Terminzahlungen nicht vollstaendig bestaetigt"));
    checkWarnings(result.getJobStatus());
    checkWarnings(result.getGlobStatus());

    Entry[] entries = ((GVRTermUebList) result).getEntries();
    Properties raw = result.getResultData();
    List<String> prefixes;
    try
    {
      prefixes = SepaTerminListSupport.prefixes(entries,raw);
    }
    catch (IllegalArgumentException e)
    {
      throw new ApplicationException(i18n.tr("Bankantwort ist unvollstaendig oder mehrdeutig; kein Abgleich"),e);
    }
    if (entries.length == 0 && !isExplicitlyEmpty(result.getJobStatus()))
      throw new ApplicationException(i18n.tr("Leere Bankantwort nicht als vollstaendige Liste bestaetigt"));
    if (entries.length > 0 && !hasSuccess(result.getJobStatus()) && result.getJobStatus().getWarnings().length == 0)
      throw new ApplicationException(i18n.tr("Bank hat den Abruf nicht bestaetigt"));
    return prefixes;
  }

  /**
   * Gleicht den vollstaendig geprueften Bankbestand mit den lokalen Auftraegen ab.
   * @param entries die von HBCI4Java gelesenen Auftraege.
   * @param raw die unveraenderten Antwortdaten.
   * @param prefixes die zu den Auftraegen gehoerenden Antwort-Praefixe.
   * @throws RemoteException
   * @throws ApplicationException
   */
  private void reconcile(Entry[] entries, Properties raw, List<String> prefixes) throws RemoteException, ApplicationException
  {
    Map<String,AuslandsUeberweisung> existing = new HashMap<String,AuslandsUeberweisung>();
    DBIterator iterator = Settings.getDBService().createList(AuslandsUeberweisung.class);
    iterator.addFilter("konto_id = ?",this.konto.getID());
    while (iterator.hasNext())
    {
      AuslandsUeberweisung local = (AuslandsUeberweisung) iterator.next();
      String id = SepaTerminListSupport.normalizedID(local.getOrderID());
      String key = id == null ? local.getMeta("transfer.bank.anonymous",null) : "id:" + id;
      if (key != null && existing.put(key,local) != null)
        throw new ApplicationException(i18n.tr("Doppelte lokale Order-ID; kein Abgleich"));
    }

    Set<String> seen = new HashSet<String>();
    Map<String,Integer> anonymousCounts = new HashMap<String,Integer>();
    List<AuslandsUeberweisung> incoming = new ArrayList<AuslandsUeberweisung>();
    for (int i = 0; i < entries.length; i++)
    {
      Entry entry = entries[i];
      String id = SepaTerminListSupport.normalizedID(entry.orderid);
      String prefix = prefixes.get(i);
      if (entry.other == null || blank(entry.other.iban) || blank(entry.other.name) ||
          entry.other.iban.length() > 40 || entry.other.name.length() > 140 ||
          (entry.other.bic != null && entry.other.bic.length() > 15) ||
          entry.value == null || !"EUR".equals(entry.value.getCurr()) || entry.date == null ||
          !Double.isFinite(entry.value.getBigDecimalValue().doubleValue()) || entry.value.getBigDecimalValue().signum() <= 0 ||
          entry.usage == null || entry.usage.length > 1)
        throw new ApplicationException(i18n.tr("Unvollstaendige oder mehrdeutige Bankantwort; kein Abgleich"));

      String key;
      if (id != null)
        key = "id:" + id;
      else
      {
        String fingerprint = SepaTerminListSupport.anonymousKey(entry);
        int count = anonymousCounts.containsKey(fingerprint) ? anonymousCounts.get(fingerprint) + 1 : 1;
        anonymousCounts.put(fingerprint,count);
        key = fingerprint + ":" + count;
      }
      if (!seen.add(key))
        throw new ApplicationException(i18n.tr("Doppelte Order-ID in der Bankantwort; kein Abgleich"));

      AuslandsUeberweisung local = (AuslandsUeberweisung) Settings.getDBService().createObject(AuslandsUeberweisung.class,null);
      local.setKonto(this.konto);
      local.setOrderID(id);
      if (id == null)
        local.setMeta("transfer.bank.anonymous",key);
      local.setTerminUeberweisung(true);
      local.setGegenkontoNummer(entry.other.iban);
      local.setGegenkontoBLZ(entry.other.bic);
      local.setGegenkontoName(entry.other.name);
      local.setBetrag(entry.value.getBigDecimalValue().doubleValue());
      local.setTermin(entry.date);
      local.setZweck(SepaTerminPain.limitUsage(entry.usage.length == 0 ? null : entry.usage[0]));
      local.setMeta("transfer.bank.change",Boolean.toString(entry.can_change));
      local.setMeta("transfer.bank.delete",Boolean.toString(entry.can_delete));
      SepaTerminPain.read(raw.getProperty(prefix + ".sepapain"),local,this.konto);
      incoming.add(local);
    }

    List<AuslandsUeberweisung> changed = new ArrayList<AuslandsUeberweisung>();
    List<AuslandsUeberweisung> added = new ArrayList<AuslandsUeberweisung>();
    this.konto.transactionBegin();
    try
    {
      for (AuslandsUeberweisung remote : incoming)
      {
        String id = SepaTerminListSupport.normalizedID(remote.getOrderID());
        String key = id == null ? remote.getMeta("transfer.bank.anonymous",null) : "id:" + id;
        AuslandsUeberweisung local = existing.get(key);
        if (local == null)
        {
          local = remote;
          local.storeBankSnapshot();
          added.add(local);
        }
        else
        {
          local.setGegenkontoNummer(remote.getGegenkontoNummer());
          local.setGegenkontoBLZ(remote.getGegenkontoBLZ());
          local.setGegenkontoName(remote.getGegenkontoName());
          local.setBetrag(remote.getBetrag());
          local.setTermin(remote.getTermin());
          local.setZweck(remote.getZweck());
          local.setEndtoEndId(remote.getEndtoEndId());
          local.setPmtInfId(remote.getPmtInfId());
          local.setPurposeCode(remote.getPurposeCode());
          for (String field : new String[] {"change", "delete", "name", "iban", "bic", "usage", "amount", "date"})
            local.setMeta("transfer.bank." + field,remote.getMeta("transfer.bank." + field,null));
          local.storeBankSnapshot();
          local.setMeta("transfer.bank.refresh",null);
          changed.add(local);
        }
      }
      for (Map.Entry<String,AuslandsUeberweisung> item : existing.entrySet())
        if (!seen.contains(item.getKey()))
        {
          AuslandsUeberweisung local = item.getValue();
          local.setMeta("transfer.bank.missing","true");
          local.setMeta("transfer.bank.refresh",null);
          local.setOrderID(null);
          local.setMeta("transfer.bank.anonymous",null);
          local.setMeta("transfer.bank.change",null);
          local.setMeta("transfer.bank.delete",null);
          changed.add(local);
        }
      this.konto.transactionCommit();
    }
    catch (RemoteException | ApplicationException | RuntimeException e)
    {
      try
      {
        this.konto.transactionRollback();
      }
      catch (RemoteException rollback)
      {
        e.addSuppressed(rollback);
      }
      DBPropertyUtil.invalidateCache(DBPropertyUtil.Prefix.META,"aueberweisung");
      throw e;
    }
    for (AuslandsUeberweisung item : changed)
      Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(item));
    for (AuslandsUeberweisung item : added)
      Application.getMessagingFactory().sendMessage(new ImportMessage(item));
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(this.konto));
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
   * Verhindert einen Abgleich mit einer fehlerhaften oder unvollstaendigen Antwort.
   * @param status der Antwortstatus.
   * @throws ApplicationException
   */
  private static void checkWarnings(HBCIStatus status) throws ApplicationException
  {
    if (!SepaTerminListSupport.isCompleteStatus(status))
      throw new ApplicationException(i18n.tr("Bankantwort fehlerhaft oder unvollstaendig; kein Abgleich"));
  }

  /**
   * Prueft, ob die Bank einen leeren Bestand ausdruecklich bestaetigt hat.
   * @param status der Antwortstatus.
   * @return true, wenn die Rueckmeldung einen leeren Bestand zulaesst.
   */
  private static boolean isExplicitlyEmpty(HBCIStatus status)
  {
    for (HBCIRetVal v : status.getRetVals())
      if ("0010".equals(v.code) || "0020".equals(v.code) || "3010".equals(v.code) || "3290".equals(v.code) || "3300".equals(v.code))
        return true;
    return false;
  }

  /**
   * Prueft, ob die Bank den Abruf erfolgreich bestaetigt hat.
   * @param status der Antwortstatus.
   * @return true, wenn eine Erfolgsrueckmeldung vorliegt.
   */
  private static boolean hasSuccess(HBCIStatus status)
  {
    for (HBCIRetVal v : status.getSuccess())
      if ("0010".equals(v.code) || "0020".equals(v.code))
        return true;
    return false;
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#markFailed(java.lang.String)
   */
  @Override
  protected String markFailed(String error)
  {
    return i18n.tr("Abruf der SEPA-Terminzahlungen fehlgeschlagen: {0}",error);
  }
}
