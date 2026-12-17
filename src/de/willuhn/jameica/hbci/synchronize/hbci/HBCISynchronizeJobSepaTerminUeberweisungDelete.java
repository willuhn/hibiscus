package de.willuhn.jameica.hbci.synchronize.hbci;

import java.rmi.RemoteException;

import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob;
import de.willuhn.jameica.hbci.server.hbci.HBCISepaTerminUeberweisungPrepareJob;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungDelete;
import de.willuhn.util.ApplicationException;

public class HBCISynchronizeJobSepaTerminUeberweisungDelete extends SynchronizeJobSepaTerminUeberweisungDelete implements HBCISynchronizeJob
{
  @Override
  public AbstractHBCIJob[] createHBCIJobs() throws RemoteException, ApplicationException
  {
    return new AbstractHBCIJob[]{new HBCISepaTerminUeberweisungPrepareJob((SepaTerminUeberweisung)getContext(CTX_ENTITY),true)};
  }
}
