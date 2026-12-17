package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

import org.kapott.hbci.GV_Result.GVRTermUebList;
import org.kapott.hbci.GV_Result.GVRTermUebList.Entry;

import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.util.ApplicationException;

/** Frischer Bankbestand als Voraussetzung fuer eine Aenderung oder Loeschung. */
public class HBCISepaTerminUeberweisungPrepareJob extends HBCISepaTerminUeberweisungListJob
{
  private final AbstractHBCISepaTerminUeberweisungMutationJob mutation;
  private boolean prepared;

  public HBCISepaTerminUeberweisungPrepareJob(SepaTerminUeberweisung order, boolean delete)
      throws RemoteException, ApplicationException
  {
    super(order.getKonto());
    mutation = delete ? new HBCISepaTerminUeberweisungDeleteJob(order) : new HBCISepaTerminUeberweisungEditJob(order);
    setExclusive(true);
  }

  @Override
  protected void markExecuted() throws RemoteException, ApplicationException
  {
    /*
     * Deutsche Kreditwirtschaft, FinTS 3.0, Geschaeftsvorfall
     * "Terminierte SEPA-Ueberweisung aendern" (HKCSA):
     * Vor der Aenderung muss der aktuelle Bestand abgeholt werden; fuer den
     * Aenderungsauftrag ist dasselbe PAIN-Schema wie in der Antwort zu nutzen.
     * Quelle: https://www.fints.org/de/spezifikation
     *
     * Kein blosses newMsg(): das sendet beide Jobs vor der Auswertung.
     * Erst ein erfolgreich ausgewerteter Abruf darf den Folgejob erzeugen.
     * Hier auch keinen DB-Abgleich ausfuehren: der wuerde die Maskenaenderungen
     * ueberschreiben. Nach erfolgreichem Aendern folgt ein eigener Bestandsabruf.
     */
    List<String> prefixes = validatedPrefixes();
    Entry[] entries = ((GVRTermUebList)getJobResult()).getEntries();
    Properties raw = getJobResult().getResultData();
    for (int i = 0; i < entries.length; i++)
    {
      Entry entry = entries[i];
      if (!mutation.orderID.equals(SepaTerminListSupport.normalizedID(entry.orderid)))
        continue;
      if (mutation.delete ? !entry.can_delete : !entry.can_change)
        throw new ApplicationException(i18n.tr("Bank erlaubt diese Aktion fuer den aktuellen Auftrag nicht"));
      String prefix = prefixes.get(i);
      mutation.prepare(raw.getProperty(prefix + ".sepapain"),raw.getProperty(prefix + ".sepadescr"));
      prepared = true;
      return;
    }
    throw new ApplicationException(i18n.tr("Bankauftrag ist nicht mehr im aktuellen Bestand; Auftrag nicht gesendet"));
  }

  @Override
  public List<AbstractHBCIJob> getFollowerJobs()
  {
    return prepared ? Collections.<AbstractHBCIJob>singletonList(mutation) : null;
  }
}
