package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

import org.kapott.hbci.GV_Result.GVRTermUebList;
import org.kapott.hbci.GV_Result.GVRTermUebList.Entry;

import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.util.ApplicationException;

/**
 * Frischer Bankbestand als Voraussetzung fuer eine Aenderung oder Loeschung.
 */
public class HBCISepaTerminUeberweisungPrepareJob extends HBCISepaTerminUeberweisungListJob
{
  private final AbstractHBCISepaTerminUeberweisungMutationJob mutation;
  private boolean prepared;

  /**
   * ct.
   * @param auftrag der zu aendernde oder zu loeschende Auftrag.
   * @param delete true, wenn der Auftrag geloescht werden soll.
   * @throws RemoteException
   * @throws ApplicationException
   */
  public HBCISepaTerminUeberweisungPrepareJob(SepaTerminUeberweisung auftrag, boolean delete)
      throws RemoteException, ApplicationException
  {
    super(auftrag.getKonto());
    this.mutation = delete ? new HBCISepaTerminUeberweisungDeleteJob(auftrag) : new HBCISepaTerminUeberweisungEditJob(auftrag);
    setExclusive(true);
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.HBCISepaTerminUeberweisungListJob#markExecuted()
   */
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
    List<String> prefixes = this.validatedPrefixes();
    Entry[] entries = ((GVRTermUebList) getJobResult()).getEntries();
    Properties raw = getJobResult().getResultData();
    for (int i = 0; i < entries.length; i++)
    {
      Entry entry = entries[i];
      if (!this.mutation.orderID.equals(SepaTerminListSupport.normalizedID(entry.orderid)))
        continue;
      if (this.mutation.delete ? !entry.can_delete : !entry.can_change)
        throw new ApplicationException(i18n.tr("Bank erlaubt diese Aktion fuer den aktuellen Auftrag nicht"));
      String prefix = prefixes.get(i);
      this.mutation.prepare(raw.getProperty(prefix + ".sepapain"),raw.getProperty(prefix + ".sepadescr"));
      this.prepared = true;
      return;
    }
    throw new ApplicationException(i18n.tr("Bankauftrag ist nicht mehr im aktuellen Bestand; Auftrag nicht gesendet." +
        " Bitte Aufträge erneut von der Bank abrufen!"));
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getFollowerJobs()
   */
  @Override
  public List<AbstractHBCIJob> getFollowerJobs()
  {
    return this.prepared ? Collections.<AbstractHBCIJob>singletonList(this.mutation) : null;
  }
}
