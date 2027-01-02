package de.willuhn.jameica.hbci.synchronize.jobs;

import de.willuhn.util.ApplicationException;

/**
 * Standard-Job zum Löschen einer SEPA-Terminüberweisung bei der Bank.
 */
public class SynchronizeJobSepaTerminUeberweisungDelete extends AbstractSynchronizeJob
{
  /**
   * @see de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob#getName()
   */
  @Override
  public String getName() throws ApplicationException
  {
    return i18n.tr("SEPA-Terminüberweisung bei der Bank löschen");
  }

  /**
   * @see de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob#isRecurring()
   */
  @Override
  public boolean isRecurring()
  {
    return false;
  }
}
