package de.willuhn.jameica.hbci.synchronize.jobs;

import de.willuhn.util.ApplicationException;

public class SynchronizeJobSepaTerminUeberweisungEdit extends AbstractSynchronizeJob
{
  @Override
  public String getName() throws ApplicationException
  {
    return i18n.tr("SEPA-Terminüberweisung bei der Bank ändern");
  }

  @Override
  public boolean isRecurring()
  {
    return false;
  }
}
