/**********************************************************************
 *
 * Copyright (c) 2004 Olaf Willuhn
 * All rights reserved.
 * 
 * This software is copyrighted work licensed under the terms of the
 * Jameica License.  Please consult the file "LICENSE" for details. 
 *
 **********************************************************************/

package de.willuhn.jameica.hbci.gui.action;

import java.util.Arrays;

import de.willuhn.datasource.rmi.DBObject;
import de.willuhn.jameica.gui.dialogs.YesNoDialog;
import de.willuhn.jameica.gui.input.CheckboxInput;
import de.willuhn.jameica.gui.util.Container;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.rmi.AuslandsUeberweisung;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.synchronize.SynchronizeBackend;
import de.willuhn.jameica.hbci.synchronize.SynchronizeEngine;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungDelete;
import de.willuhn.jameica.services.BeanService;
import de.willuhn.jameica.system.Application;
import de.willuhn.jameica.system.OperationCanceledException;
import de.willuhn.logging.Logger;
import de.willuhn.util.ApplicationException;
import de.willuhn.util.I18N;

/**
 * Ueberschrieben, um zu schecken, ob Termin-Ueberweisungen dabei sind,
 * die bereits an die Bank gesendet wurden.
 */
public class AuslandsUeberweisungDelete extends DBObjectDelete
{
  private final static I18N i18n = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N();
  
  /**
   * @see de.willuhn.jameica.hbci.gui.action.DBObjectDelete#handleAction(java.lang.Object)
   */
  @Override
  public void handleAction(Object context) throws ApplicationException
  {
    if (context == null)
      throw new ApplicationException(i18n.tr("Keine zu löschenden Daten ausgewählt"));

    if (!(context instanceof AuslandsUeberweisung) && !(context instanceof AuslandsUeberweisung[]))
    {
      Logger.warn("wrong type to delete: " + context.getClass());
      return;
    }
    
    
    try
    {
      boolean array = (context instanceof AuslandsUeberweisung[]);
      
      AuslandsUeberweisung[] list = null;
      if (array)
        list = (AuslandsUeberweisung[]) context;
      else
        list = new AuslandsUeberweisung[]{(AuslandsUeberweisung)context}; // Array mit einem Element

      for (AuslandsUeberweisung a : list)
      {
        if (a.getOrderID() == null)
          continue;
        if (list.length != 1)
          throw new ApplicationException(i18n.tr("Bankseitige Terminauftr\u00e4ge bitte einzeln l\u00f6schen."));
        this.deleteBankauftrag(a);
        return;
      }

      int count = 0;
      for (AuslandsUeberweisung a:list)
      {
        if (!a.isNewObject() && a.ausgefuehrt() && a.isTerminUeberweisung())
          count++;
      }
      
      if (count > 0)
      {
        String msg = null;
        
        if (array)
        {
          if (count == 1)
          {
            msg = i18n.tr("Einer der Aufträge wurde bereits als bankseitige SEPA-Terminüberweisung gesendet.\n" +
                          "Das Löschen des Auftrages geschieht nur lokal in Hibiscus. Melden Sie sich\n" +
                          "daher ggf. auf der Webseite Ihrer Bank an und löschen den Auftrag auch dort,\n" +
                          "wenn er nicht ausgeführt werden soll.\n\n" +
                          "Aufträge lokal in Hibiscus löschen?");
          }
          else
          {
            msg = i18n.tr("{0} Aufträge wurden bereits als bankseitige SEPA-Terminüberweisung gesendet.\n" +
                          "Das Löschen dieser Aufträge geschieht nur lokal in Hibiscus. Melden Sie sich\n" +
                          "daher ggf. auf der Webseite Ihrer Bank an und löschen diese auch dort,\n" +
                          "wenn sie nicht ausgeführt werden sollen.\n\n" +
                          "Aufträge lokal in Hibiscus löschen?",Integer.toString(count));
          }
        }
        else
        {
          msg = i18n.tr("Der Auftrag wurde bereits als bankseitige SEPA-Terminüberweisung gesendet.\n" +
                        "Das Löschen des Auftrages geschieht nur lokal in Hibiscus. Melden Sie sich\n" +
                        "daher ggf. auf der Webseite Ihrer Bank an und löschen den Auftrag auch dort,\n" +
                        "wenn er nicht ausgeführt werden soll.\n\n" +
                        "Auftrag lokal in Hibiscus löschen?");
        }
        
        if (!Application.getCallback().askUser(msg))
          return;
      }
    }
    catch (OperationCanceledException oce)
    {
      throw oce;
    }
    catch (ApplicationException ae)
    {
      throw ae;
    }
    catch (Exception e)
    {
      Logger.error("error while checking object",e);
      throw new ApplicationException(i18n.tr("Fehler beim L\u00f6schen des Auftrages: {0}",e.getMessage()),e);
    }
    
    super.handleAction(context);
  }

  private void deleteBankauftrag(final AuslandsUeberweisung u) throws Exception
  {
    final boolean bankLoeschbar = u.canDelete();
    final CheckboxInput bank = new CheckboxInput(bankLoeschbar);
    bank.setEnabled(bankLoeschbar);
    YesNoDialog dialog = new YesNoDialog(YesNoDialog.POSITION_CENTER)
    {
      @Override
      protected void extend(Container container) throws Exception
      {
        container.addCheckbox(bank,i18n.tr("Auftrag auch bei der Bank l\u00f6schen."));
        if (!bankLoeschbar)
          container.addText(i18n.tr("L\u00f6schen bei der Bank ist nicht verf\u00fcgbar. Bitte zuerst die Terminauftr\u00e4ge abrufen."),true);
        container.addText(i18n.tr("Ohne Bankl\u00f6schung bleibt der Auftrag bei der Bank bestehen."),true);
        super.extend(container);
      }
    };
    dialog.setTitle(i18n.tr("Terminauftrag l\u00f6schen"));
    dialog.setText(i18n.tr("Wollen Sie diesen Auftrag wirklich l\u00f6schen?"));
    if (!Boolean.TRUE.equals(dialog.open()))
      return;
    if (!Boolean.TRUE.equals(bank.getValue()))
    {
      new DBObjectDelete()
      {
        @Override
        protected boolean confirmDelete(DBObject[] list)
        {
          return true;
        }
      }.handleAction(u);
      return;
    }

    Konto konto = u.getKonto();
    BeanService service = Application.getBootLoader().getBootable(BeanService.class);
    SynchronizeBackend backend = service.get(SynchronizeEngine.class).getBackend(SynchronizeJobSepaTerminUeberweisungDelete.class,konto);
    SynchronizeJob job = backend.create(SynchronizeJobSepaTerminUeberweisungDelete.class,konto);
    job.setContext(SynchronizeJob.CTX_ENTITY,u);
    backend.execute(Arrays.asList(job));
  }

}


