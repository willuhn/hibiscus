package de.willuhn.jameica.hbci.synchronize.hbci;

import java.rmi.RemoteException;

import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob;
import de.willuhn.jameica.hbci.server.hbci.HBCISepaTerminUeberweisungListJob;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungList;
import de.willuhn.util.ApplicationException;

public class HBCISynchronizeJobSepaTerminUeberweisungList extends SynchronizeJobSepaTerminUeberweisungList implements HBCISynchronizeJob
{
  @Override
  public AbstractHBCIJob[] createHBCIJobs() throws RemoteException, ApplicationException
  {
    return new AbstractHBCIJob[]{new HBCISepaTerminUeberweisungListJob((Konto)getContext(CTX_ENTITY))};
  }
}
