package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;
import java.util.Collections;
import java.util.List;

import org.kapott.hbci.GV.HBCIJob;
import org.kapott.hbci.GV_Result.GVRTermUebEdit;

import de.willuhn.jameica.hbci.messaging.ObjectChangedMessage;
import de.willuhn.jameica.hbci.rmi.AuslandsUeberweisung;
import de.willuhn.jameica.hbci.server.hbci.tests.PreTimeRestriction;
import de.willuhn.jameica.messaging.StatusBarMessage;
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
  public HBCISepaTerminUeberweisungEditJob(AuslandsUeberweisung auftrag) throws RemoteException, ApplicationException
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
      newID = SepaTerminListSupport.normalizedID(result.getOrderId());
      oldID = SepaTerminListSupport.normalizedID(result.getOrderIdOld());
    }
    boolean uncertain = newID == null || (oldID != null && !this.orderID.equals(oldID));
    this.auftrag.setMeta("transfer.bank.submitted","true");
    this.auftrag.setMeta("transfer.bank.refresh","true");
    this.auftrag.setOrderID(uncertain ? null : newID);
    this.auftrag.setMeta("transfer.bank.change",null);
    this.auftrag.setMeta("transfer.bank.delete",null);
    this.confirmed = true;
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(this.auftrag));
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(this.konto));
    if (uncertain)
    {
      Logger.warn("Aenderung bestaetigt, aber Bank-Order-ID ungeklaert; Bestand wird erneut abgerufen");
      Application.getMessagingFactory().sendMessage(new StatusBarMessage(
          i18n.tr("\u00c4nderung best\u00e4tigt, aber die neue Auftragsnummer ist unklar. Bitte den Bankbestand pr\u00fcfen."),
          StatusBarMessage.TYPE_INFO));
    }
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
