package de.willuhn.jameica.hbci.synchronize.hbci;

import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;

import javax.annotation.Resource;

import de.willuhn.annotation.Lifecycle;
import de.willuhn.annotation.Lifecycle.Type;
import de.willuhn.jameica.hbci.SynchronizeOptions;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.server.BPDUtil;
import de.willuhn.jameica.hbci.server.BPDUtil.Query;
import de.willuhn.jameica.hbci.server.BPDUtil.Support;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungDelete;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungEdit;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungList;
import de.willuhn.logging.Logger;

/**
 * Job-Provider für bankseitige SEPA-Terminüberweisungen.
 */
@Lifecycle(Type.CONTEXT)
public class HBCISynchronizeJobProviderSepaTerminUeberweisung extends AbstractHBCISynchronizeJobProvider
{
  @Resource
  private HBCISynchronizeBackend backend;

  /**
   * @see de.willuhn.jameica.hbci.synchronize.SynchronizeJobProvider#getSynchronizeJobs(de.willuhn.jameica.hbci.rmi.Konto)
   */
  @Override
  public List<SynchronizeJob> getSynchronizeJobs(Konto konto)
  {
    List<SynchronizeJob> jobs = new LinkedList<SynchronizeJob>();

    for (Konto k : this.backend.getSynchronizeKonten(konto))
    {
      try
      {
        if (!new SynchronizeOptions(k).getSyncSepaTerminUeberweisungen())
          continue;

        if (!this.supports(HBCISynchronizeJobSepaTerminUeberweisungList.class,k))
        {
          Logger.info("scheduled transfer retrieval is not supported by the stored bank or account parameters");
          continue;
        }

        SynchronizeJob job = this.backend.create(SynchronizeJobSepaTerminUeberweisungList.class,k);
        job.setContext(SynchronizeJob.CTX_ENTITY,k);
        jobs.add(job);
      }
      catch (Exception e)
      {
        Logger.error("unable to create scheduled transfer synchronization job",e);
      }
    }
    return jobs;
  }

  @Override
  public boolean supports(Class<? extends SynchronizeJob> type, Konto konto)
  {
    Query query;
    if (SynchronizeJobSepaTerminUeberweisungList.class.isAssignableFrom(type))
      query = Query.TerminList;
    else if (SynchronizeJobSepaTerminUeberweisungEdit.class.isAssignableFrom(type))
      query = Query.TerminEdit;
    else if (SynchronizeJobSepaTerminUeberweisungDelete.class.isAssignableFrom(type))
      query = Query.TerminDelete;
    else
      return false;

    Support support = BPDUtil.getSupport(konto,query);
    if (support == null || !support.isSupported())
      return false;
    // Jede Mutation benoetigt zuvor den aktuellen Bankbestand.
    Support list = query == Query.TerminList ? support : BPDUtil.getSupport(konto,Query.TerminList);
    return list != null && list.isSupported();
  }

  @Override
  public List<Class<? extends SynchronizeJob>> getJobTypes()
  {
    return Arrays.<Class<? extends SynchronizeJob>>asList(
        HBCISynchronizeJobSepaTerminUeberweisungList.class,
        HBCISynchronizeJobSepaTerminUeberweisungEdit.class,
        HBCISynchronizeJobSepaTerminUeberweisungDelete.class);
  }

  @Override
  public int compareTo(Object other)
  {
    return -1;
  }
}
