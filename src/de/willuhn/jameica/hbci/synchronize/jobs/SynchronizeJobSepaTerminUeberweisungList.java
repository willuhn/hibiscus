package de.willuhn.jameica.hbci.synchronize.jobs;

import java.rmi.RemoteException;

import de.willuhn.jameica.hbci.gui.action.SepaTerminUeberweisungList;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.util.ApplicationException;

public class SynchronizeJobSepaTerminUeberweisungList extends AbstractSynchronizeJob
{
  @Override
  public String getName() throws ApplicationException
  {
    try
    {
      Konto konto = (Konto) getContext(CTX_ENTITY);
      return i18n.tr("{0}: SEPA-Terminüberweisungen abrufen",konto.getLongName());
    }
    catch (RemoteException e)
    {
      throw new ApplicationException(i18n.tr("Auftragsbezeichnung nicht ermittelbar: {0}",e.getMessage()),e);
    }
  }

  @Override
  public void configure() throws ApplicationException
  {
    new SepaTerminUeberweisungList().handleAction(null);
  }

  @Override
  public boolean isRecurring()
  {
    return true;
  }
}
