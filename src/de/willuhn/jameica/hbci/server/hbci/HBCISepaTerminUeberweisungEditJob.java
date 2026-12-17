package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;
import java.util.Collections;
import java.util.List;

import org.kapott.hbci.GV.HBCIJob;
import org.kapott.hbci.GV_Result.GVRTermUebEdit;

import de.willuhn.jameica.hbci.messaging.ObjectChangedMessage;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.server.hbci.tests.PreTimeRestriction;
import de.willuhn.jameica.system.Application;
import de.willuhn.logging.Logger;
import de.willuhn.util.ApplicationException;

/** Aendert eine eindeutig identifizierte bankseitige Terminzahlung. */
public class HBCISepaTerminUeberweisungEditJob extends AbstractHBCISepaTerminUeberweisungMutationJob
{
  private boolean confirmed;
  public HBCISepaTerminUeberweisungEditJob(SepaTerminUeberweisung auftrag) throws RemoteException, ApplicationException
  {
    super(auftrag,false);
  }

  public String getIdentifier() { return "TermUebSEPAEdit"; }
  public String getName() throws RemoteException { return i18n.tr("SEPA-Terminzahlung aendern: {0}",auftrag.getGegenkontoName()); }

  public void setJob(HBCIJob job) throws RemoteException, ApplicationException
  {
    new PreTimeRestriction(executionDate,job.getJobRestrictions()).test();
    super.setJob(job);
  }

  protected void markExecuted() throws RemoteException, ApplicationException
  {
    requireConfirmation();
    String newID = null;
    String oldID = null;
    if (getJobResult() instanceof GVRTermUebEdit)
    {
      GVRTermUebEdit result = (GVRTermUebEdit) getJobResult();
      newID = result.getOrderId();
      oldID = result.getOrderIdOld();
    }
    boolean uncertain = newID == null || newID.trim().isEmpty() ||
        (oldID != null && !oldID.trim().isEmpty() && !orderID.equals(oldID));
    auftrag.markBankEditConfirmed(uncertain ? null : newID.trim(),uncertain);
    auftrag.store();
    confirmed = true;
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(auftrag));
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(konto));
    if (uncertain)
      Logger.warn("Aenderung bestaetigt, aber Bank-Order-ID ungeklaert; Bestand wird erneut abgerufen");
  }

  public List<AbstractHBCIJob> getFollowerJobs() throws RemoteException, ApplicationException
  {
    return confirmed ? Collections.<AbstractHBCIJob>singletonList(new HBCISepaTerminUeberweisungListJob(konto)) : null;
  }

  protected String markFailed(String error) { return i18n.tr("Aenderung der SEPA-Terminzahlung fehlgeschlagen: {0}",error); }
}
