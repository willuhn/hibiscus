package de.willuhn.jameica.hbci.gui.action;

import java.rmi.RemoteException;
import java.util.Arrays;

import de.willuhn.jameica.gui.Action;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.gui.dialogs.SepaTerminUeberweisungConfirm;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.synchronize.SynchronizeBackend;
import de.willuhn.jameica.hbci.synchronize.SynchronizeEngine;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungDelete;
import de.willuhn.jameica.services.BeanService;
import de.willuhn.jameica.system.Application;
import de.willuhn.util.ApplicationException;
import de.willuhn.util.I18N;

/**
 * Action zum Löschen einer bankseitigen SEPA-Terminüberweisung.
 */
public class SepaTerminUeberweisungDelete implements Action
{
  private static final I18N i18n = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N();

  /**
   * @see de.willuhn.jameica.gui.Action#handleAction(java.lang.Object)
   */
  @Override
  public void handleAction(Object context) throws ApplicationException
  {
    this.execute(context,null);
  }

  /**
   * Löscht den Auftrag nach Bestätigung bei der Bank.
   * @param context der zu löschende Auftrag.
   * @param beforeExecute wird unmittelbar vor der Ausführung aufgerufen oder ist null.
   * @throws ApplicationException wenn der Auftrag nicht gelöscht werden kann.
   */
  public void execute(Object context, Runnable beforeExecute) throws ApplicationException
  {
    if (!(context instanceof SepaTerminUeberweisung))
      throw new ApplicationException(i18n.tr("Keine SEPA-Terminüberweisung ausgewählt"));
    SepaTerminUeberweisung transfer = (SepaTerminUeberweisung)context;
    try
    {
      if (!transfer.canDelete())
        throw new ApplicationException(i18n.tr("Die Bank erlaubt das Löschen dieses Auftrags nicht"));
      if (!SepaTerminUeberweisungConfirm.ask(i18n.tr("Diese Terminüberweisung bei der Bank löschen?")))
        return;
      Konto konto = transfer.getKonto();
      BeanService service = Application.getBootLoader().getBootable(BeanService.class);
      SynchronizeEngine engine = service.get(SynchronizeEngine.class);
      SynchronizeBackend backend = engine.getBackend(SynchronizeJobSepaTerminUeberweisungDelete.class,konto);
      SynchronizeJob job = backend.create(SynchronizeJobSepaTerminUeberweisungDelete.class,konto);
      job.setContext(SynchronizeJob.CTX_ENTITY,transfer);
      if (beforeExecute != null)
        beforeExecute.run();
      backend.execute(Arrays.asList(job));
    }
    catch (RemoteException e)
    {
      throw new ApplicationException(i18n.tr("Fehler beim Löschen des Auftrags: {0}",e.getMessage()),e);
    }
  }
}
