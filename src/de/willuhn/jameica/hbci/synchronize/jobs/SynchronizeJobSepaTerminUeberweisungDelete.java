package de.willuhn.jameica.hbci.synchronize.jobs;

import de.willuhn.util.ApplicationException;

public class SynchronizeJobSepaTerminUeberweisungDelete extends AbstractSynchronizeJob
{
  @Override
  public String getName() throws ApplicationException
  {
    return i18n.tr("SEPA-Terminüberweisung bei der Bank löschen");
  }

  @Override
  public boolean isRecurring()
  {
    return false;
  }
}
