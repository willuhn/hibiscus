package de.willuhn.jameica.hbci.gui.action;

import java.rmi.RemoteException;

import de.willuhn.jameica.gui.Action;
import de.willuhn.jameica.gui.GUI;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.Settings;
import de.willuhn.jameica.hbci.rmi.AuslandsUeberweisung;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.server.AuslandsUeberweisungTyp;
import de.willuhn.jameica.system.Application;
import de.willuhn.logging.Logger;
import de.willuhn.util.ApplicationException;
import de.willuhn.util.I18N;

/**
 * Erstellt einen neuen Terminauftrag, optional aus einer bankseitigen Vorlage.
 */
public class SepaTerminUeberweisungNew implements Action
{
  private static final I18N i18n = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N();
  private final boolean duplicate;

  /**
   * Erzeugt die Action für einen neuen Terminauftrag.
   * @param duplicate true, wenn der übergebene Auftrag dupliziert werden soll.
   */
  public SepaTerminUeberweisungNew(boolean duplicate)
  {
    this.duplicate = duplicate;
  }

  /**
   * @see de.willuhn.jameica.gui.Action#handleAction(java.lang.Object)
   */
  @Override
  public void handleAction(Object context) throws ApplicationException
  {
    if (this.duplicate && !(context instanceof SepaTerminUeberweisung))
      throw new ApplicationException(i18n.tr("Keine zu duplizierenden Daten angegeben"));

    AuslandsUeberweisung transfer;
    try
    {
      transfer = Settings.getDBService().createObject(AuslandsUeberweisung.class,null);
      AuslandsUeberweisungTyp.TERMIN.apply(transfer);
      if (this.duplicate)
      {
        SepaTerminUeberweisung source = (SepaTerminUeberweisung) context;
        transfer.setKonto(source.getKonto());
        transfer.setGegenkontoName(source.getGegenkontoName());
        transfer.setGegenkontoNummer(source.getGegenkontoNummer());
        transfer.setGegenkontoBLZ(source.getGegenkontoBLZ());
        transfer.setBetrag(source.getBetrag());
        transfer.setZweck(source.getZweck());
        transfer.setZweck2(source.getZweck2());
        transfer.setWeitereVerwendungszwecke(source.getWeitereVerwendungszwecke());
        transfer.setTermin(source.getTermin());
        transfer.setEndtoEndId(source.getEndtoEndId());
        transfer.setPmtInfId(source.getPmtInfId());
        transfer.setPurposeCode(source.getPurposeCode());
      }
    }
    catch (RemoteException e)
    {
      Logger.error("unable to prepare scheduled transfer",e);
      throw new ApplicationException(i18n.tr("Fehler beim Erstellen des Terminauftrags"),e);
    }
    GUI.startView(de.willuhn.jameica.hbci.gui.views.AuslandsUeberweisungNew.class,transfer);
  }
}
