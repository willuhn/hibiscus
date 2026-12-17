package de.willuhn.jameica.hbci.gui.action;

import de.willuhn.jameica.gui.Action;
import de.willuhn.jameica.gui.GUI;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.system.Application;
import de.willuhn.util.ApplicationException;

/**
 * Action zum Öffnen einer bankseitigen SEPA-Terminüberweisung.
 */
public class SepaTerminUeberweisungOpen implements Action
{
  /**
   * @see de.willuhn.jameica.gui.Action#handleAction(java.lang.Object)
   */
  @Override
  public void handleAction(Object context) throws ApplicationException
  {
    if (!(context instanceof SepaTerminUeberweisung))
      throw new ApplicationException(Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N().tr("Keine SEPA-Terminüberweisung ausgewählt"));
    GUI.startView(de.willuhn.jameica.hbci.gui.views.SepaTerminUeberweisungDetail.class,context);
  }
}
