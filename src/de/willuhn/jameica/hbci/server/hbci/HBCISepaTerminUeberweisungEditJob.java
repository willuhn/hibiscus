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

/**
 * Job fuer "SEPA-Termin-Ueberweisung aendern".
 */
public class HBCISepaTerminUeberweisungEditJob extends AbstractHBCISepaTerminUeberweisungMutationJob
{
  private boolean confirmed;

  /**
   * ct.
   * @param auftrag der zu aendernde Auftrag.
   * @throws RemoteException
   * @throws ApplicationException
   */
  public HBCISepaTerminUeberweisungEditJob(SepaTerminUeberweisung auftrag) throws RemoteException, ApplicationException
  {
    super(auftrag,false);
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getIdentifier()
   */
  @Override
  public String getIdentifier()
  {
    return "TermUebSEPAEdit";
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getName()
   */
  @Override
  public String getName() throws RemoteException
  {
    return i18n.tr("SEPA-Terminzahlung aendern: {0}",this.auftrag.getGegenkontoName());
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#setJob(org.kapott.hbci.GV.HBCIJob)
   */
  @Override
  public void setJob(HBCIJob job) throws RemoteException, ApplicationException
  {
    new PreTimeRestriction(this.executionDate,job.getJobRestrictions()).test();
    super.setJob(job);
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#markExecuted()
   */
  @Override
  protected void markExecuted() throws RemoteException, ApplicationException
  {
    this.requireConfirmation();
    String newID = null;
    String oldID = null;
    if (getJobResult() instanceof GVRTermUebEdit)
    {
      GVRTermUebEdit result = (GVRTermUebEdit) getJobResult();
      newID = result.getOrderId();
      oldID = result.getOrderIdOld();
    }
    boolean uncertain = newID == null || newID.trim().isEmpty() ||
        (oldID != null && !oldID.trim().isEmpty() && !this.orderID.equals(oldID));
    this.auftrag.markBankEditConfirmed(uncertain ? null : newID.trim(),uncertain);
    this.auftrag.store();
    this.confirmed = true;
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(this.auftrag));
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(this.konto));
    if (uncertain)
      Logger.warn("Aenderung bestaetigt, aber Bank-Order-ID ungeklaert; Bestand wird erneut abgerufen");
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getFollowerJobs()
   */
  @Override
  public List<AbstractHBCIJob> getFollowerJobs() throws RemoteException, ApplicationException
  {
    return this.confirmed ? Collections.<AbstractHBCIJob>singletonList(new HBCISepaTerminUeberweisungListJob(this.konto)) : null;
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#markFailed(java.lang.String)
   */
  @Override
  protected String markFailed(String error)
  {
    return i18n.tr("Aenderung der SEPA-Terminzahlung fehlgeschlagen: {0}",error);
  }
}
