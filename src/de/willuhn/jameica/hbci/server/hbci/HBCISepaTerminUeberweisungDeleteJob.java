package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;

import de.willuhn.jameica.hbci.messaging.ObjectChangedMessage;
import de.willuhn.jameica.hbci.messaging.ObjectDeletedMessage;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.system.Application;
import de.willuhn.util.ApplicationException;

/**
 * Job fuer "SEPA-Termin-Ueberweisung loeschen".
 */
public class HBCISepaTerminUeberweisungDeleteJob extends AbstractHBCISepaTerminUeberweisungMutationJob
{
  /**
   * ct.
   * @param auftrag der zu loeschende Auftrag.
   * @throws RemoteException
   * @throws ApplicationException
   */
  public HBCISepaTerminUeberweisungDeleteJob(SepaTerminUeberweisung auftrag) throws RemoteException, ApplicationException
  {
    super(auftrag,true);
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getIdentifier()
   */
  @Override
  public String getIdentifier()
  {
    return "TermUebSEPADel";
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getName()
   */
  @Override
  public String getName() throws RemoteException
  {
    return i18n.tr("SEPA-Terminzahlung loeschen: {0}",this.auftrag.getGegenkontoName());
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#markExecuted()
   */
  @Override
  protected void markExecuted() throws RemoteException, ApplicationException
  {
    this.requireConfirmation();
    String id = this.auftrag.getID();
    this.auftrag.delete();
    Application.getMessagingFactory().sendMessage(new ObjectDeletedMessage(this.auftrag,id));
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(this.konto));
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#markFailed(java.lang.String)
   */
  @Override
  protected String markFailed(String error)
  {
    return i18n.tr("Loeschen der SEPA-Terminzahlung fehlgeschlagen: {0}",error);
  }
}
