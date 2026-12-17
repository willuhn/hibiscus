package de.willuhn.jameica.hbci.gui.dialogs;

import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.system.Application;
import de.willuhn.jameica.system.OperationCanceledException;
import de.willuhn.util.ApplicationException;

public class SepaTerminUeberweisungConfirm
{
  public static boolean ask(String question) throws ApplicationException
  {
    try
    {
      return Application.getCallback().askUser(question);
    }
    catch (OperationCanceledException e)
    {
      return false;
    }
    catch (Exception e)
    {
      throw new ApplicationException(Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N().tr("Bestätigung fehlgeschlagen: {0}",e.getMessage()),e);
    }
  }
}
