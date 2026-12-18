package de.willuhn.jameica.hbci.gui.action;

import java.util.Arrays;

import de.willuhn.jameica.gui.Action;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.gui.dialogs.KontoAuswahlDialog;
import de.willuhn.jameica.hbci.gui.filter.KontoFilter;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.server.KontoUtil;
import de.willuhn.jameica.hbci.synchronize.SynchronizeBackend;
import de.willuhn.jameica.hbci.synchronize.SynchronizeEngine;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungList;
import de.willuhn.jameica.services.BeanService;
import de.willuhn.jameica.system.Application;
import de.willuhn.jameica.system.OperationCanceledException;
import de.willuhn.util.ApplicationException;
import de.willuhn.util.I18N;

/**
 * Action zum Abrufen der SEPA-Terminüberweisungen eines Kontos.
 */
public class KontoFetchSepaTerminUeberweisungen implements Action
{
  private static final I18N i18n = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N();

  /**
   * @see de.willuhn.jameica.gui.Action#handleAction(java.lang.Object)
   */
  @Override
  public void handleAction(Object context) throws ApplicationException
  {
    if (!(context instanceof Konto))
    {
      try
      {
        if (KontoUtil.getKonten(KontoFilter.FOREIGN).isEmpty())
          throw new ApplicationException(i18n.tr("Kein aktives Online-Konto mit IBAN vorhanden"));
        context = new KontoAuswahlDialog(null,KontoFilter.FOREIGN,KontoAuswahlDialog.POSITION_CENTER).open();
      }
      catch (OperationCanceledException e)
      {
        return;
      }
      catch (ApplicationException e)
      {
        throw e;
      }
      catch (Exception e)
      {
        throw new ApplicationException(i18n.tr("Fehler bei der Auswahl des Kontos: {0}",e.getMessage()),e);
      }
    }

    if (!(context instanceof Konto))
      throw new ApplicationException(i18n.tr("Kein Konto ausgewählt"));

    Konto konto = (Konto)context;
    BeanService service = Application.getBootLoader().getBootable(BeanService.class);
    SynchronizeEngine engine = service.get(SynchronizeEngine.class);
    String unsupported = i18n.tr("Der Abruf von Terminüberweisungen wird für dieses Konto laut den gespeicherten Bankdaten nicht unterstützt. Bitte synchronisieren Sie gegebenenfalls den Bankzugang.");
    SynchronizeBackend backend;
    try
    {
      backend = engine.getBackend(SynchronizeJobSepaTerminUeberweisungList.class,konto);
    }
    catch (ApplicationException e)
    {
      throw new ApplicationException(unsupported,e);
    }
    if (!backend.supports(SynchronizeJobSepaTerminUeberweisungList.class,konto))
      throw new ApplicationException(unsupported);
    SynchronizeJob job = backend.create(SynchronizeJobSepaTerminUeberweisungList.class,konto);
    job.setContext(SynchronizeJob.CTX_ENTITY,konto);
    backend.execute(Arrays.asList(job));
  }
}
