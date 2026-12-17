package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;

import de.willuhn.jameica.hbci.messaging.ObjectChangedMessage;
import de.willuhn.jameica.hbci.messaging.ObjectDeletedMessage;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.system.Application;
import de.willuhn.util.ApplicationException;

/** Loescht eine bankseitige Terminzahlung anhand der frisch abgerufenen Bankdaten. */
public class HBCISepaTerminUeberweisungDeleteJob extends AbstractHBCISepaTerminUeberweisungMutationJob
{
  public HBCISepaTerminUeberweisungDeleteJob(SepaTerminUeberweisung auftrag) throws RemoteException, ApplicationException
  {
    super(auftrag,true);
  }

  public String getIdentifier() { return "TermUebSEPADel"; }
  public String getName() throws RemoteException { return i18n.tr("SEPA-Terminzahlung loeschen: {0}",auftrag.getGegenkontoName()); }

  protected void markExecuted() throws RemoteException, ApplicationException
  {
    requireConfirmation();
    String id = auftrag.getID();
    auftrag.delete();
    Application.getMessagingFactory().sendMessage(new ObjectDeletedMessage(auftrag,id));
    Application.getMessagingFactory().sendMessage(new ObjectChangedMessage(konto));
  }

  protected String markFailed(String error) { return i18n.tr("Loeschen der SEPA-Terminzahlung fehlgeschlagen: {0}",error); }
}
