package de.willuhn.jameica.hbci.synchronize.jobs;

import java.rmi.RemoteException;

import de.willuhn.jameica.hbci.gui.action.SepaTerminUeberweisungList;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.util.ApplicationException;

/**
 * Standard-Job zum Abrufen der SEPA-Terminüberweisungen.
 */
public class SynchronizeJobSepaTerminUeberweisungList extends AbstractSynchronizeJob
{
  /**
   * @see de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob#getName()
   */
  @Override
  public String getName() throws ApplicationException
  {
    try
    {
      Konto konto = (Konto) this.getContext(CTX_ENTITY);
      return i18n.tr("{0}: SEPA-Terminüberweisungen abrufen",konto.getLongName());
    }
    catch (RemoteException e)
    {
      throw new ApplicationException(i18n.tr("Auftragsbezeichnung nicht ermittelbar: {0}",e.getMessage()),e);
    }
  }

  /**
   * @see de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob#configure()
   */
  @Override
  public void configure() throws ApplicationException
  {
    new SepaTerminUeberweisungList().handleAction(null);
  }

  /**
   * @see de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob#isRecurring()
   */
  @Override
  public boolean isRecurring()
  {
    return true;
  }
}
