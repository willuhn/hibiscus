package de.willuhn.jameica.hbci.gui.views;

import de.willuhn.datasource.GenericObject;
import de.willuhn.jameica.gui.AbstractView;
import de.willuhn.jameica.gui.Action;
import de.willuhn.jameica.gui.GUI;
import de.willuhn.jameica.gui.internal.action.Print;
import de.willuhn.jameica.gui.formatter.CurrencyFormatter;
import de.willuhn.jameica.gui.formatter.DateFormatter;
import de.willuhn.jameica.gui.parts.ButtonArea;
import de.willuhn.jameica.gui.parts.CheckedSingleContextMenuItem;
import de.willuhn.jameica.gui.parts.Column;
import de.willuhn.jameica.gui.parts.ContextMenu;
import de.willuhn.jameica.gui.parts.ContextMenuItem;
import de.willuhn.jameica.gui.parts.TablePart;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.HBCIProperties;
import de.willuhn.jameica.hbci.Settings;
import de.willuhn.jameica.hbci.gui.action.KontoFetchSepaTerminUeberweisungen;
import de.willuhn.jameica.hbci.gui.action.SepaTerminUeberweisungDelete;
import de.willuhn.jameica.hbci.gui.action.SepaTerminUeberweisungNew;
import de.willuhn.jameica.hbci.gui.action.SepaTerminUeberweisungOpen;
import de.willuhn.jameica.hbci.gui.formatter.IbanFormatter;
import de.willuhn.jameica.hbci.gui.parts.columns.KontoColumn;
import de.willuhn.jameica.hbci.io.print.PrintSupportSepaTerminUeberweisung;
import de.willuhn.jameica.hbci.messaging.ObjectChangedMessage;
import de.willuhn.jameica.hbci.messaging.ObjectMessage;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.messaging.Message;
import de.willuhn.jameica.messaging.MessageConsumer;
import de.willuhn.jameica.system.Application;
import de.willuhn.util.ApplicationException;
import de.willuhn.util.I18N;

/**
 * Zeigt die bankseitigen SEPA-Terminüberweisungen an.
 */
public class SepaTerminUeberweisungList extends AbstractView
{
  private static final I18N i18n = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N();
  private final MessageConsumer consumer = new MessageConsumer()
  {
    /**
     * @see de.willuhn.jameica.messaging.MessageConsumer#getExpectedMessageTypes()
     */
    @Override
    public Class[] getExpectedMessageTypes()
    {
      return new Class[]{ObjectChangedMessage.class};
    }

    /**
     * @see de.willuhn.jameica.messaging.MessageConsumer#handleMessage(de.willuhn.jameica.messaging.Message)
     */
    @Override
    public void handleMessage(Message message) throws Exception
    {
      GenericObject object = ((ObjectMessage)message).getObject();
      if (object instanceof Konto)
        GUI.startView(SepaTerminUeberweisungList.this,null);
    }

    /**
     * @see de.willuhn.jameica.messaging.MessageConsumer#autoRegister()
     */
    @Override
    public boolean autoRegister()
    {
      return false;
    }
  };

  /**
   * @see de.willuhn.jameica.gui.AbstractView#bind()
   */
  @Override
  public void bind() throws Exception
  {
    GUI.getView().setTitle(i18n.tr("Bankseitige SEPA-Terminüberweisungen"));
    ButtonArea buttons = new ButtonArea();
    buttons.addButton(i18n.tr("Terminüberweisungen abrufen..."),new KontoFetchSepaTerminUeberweisungen(),null,false,"mail-send-receive.png");
    buttons.paint(this.getParent());

    TablePart table = new TablePart(Settings.getDBService().createList(SepaTerminUeberweisung.class),new SepaTerminUeberweisungOpen());
    table.addColumn(new KontoColumn());
    table.addColumn(i18n.tr("Empfänger"),"empfaenger_name");
    table.addColumn(i18n.tr("IBAN"),"empfaenger_konto",new IbanFormatter());
    table.addColumn(i18n.tr("BIC"),"empfaenger_bic");
    table.addColumn(i18n.tr("Verwendungszweck"),"zweck");
    table.addColumn(i18n.tr("Betrag"),"betrag",new CurrencyFormatter(HBCIProperties.CURRENCY_DEFAULT_DE,HBCI.DECIMALFORMAT));
    table.addColumn(i18n.tr("Ausführungstermin"),"termin",new DateFormatter(HBCI.DATEFORMAT),false,Column.ALIGN_RIGHT);
    ContextMenu menu = new ContextMenu();
    menu.addItem(new CheckedSingleContextMenuItem(i18n.tr("Öffnen"),new SepaTerminUeberweisungOpen(),"document-open.png"));
    menu.addItem(new ContextMenuItem(i18n.tr("Neue Terminüberweisung..."),new SepaTerminUeberweisungNew(false),"text-x-generic.png"));
    menu.addItem(new CheckedSingleContextMenuItem(i18n.tr("Bei der Bank löschen..."),new SepaTerminUeberweisungDelete(),"user-trash-full.png"));
    menu.addItem(ContextMenuItem.SEPARATOR);
    menu.addItem(new CheckedSingleContextMenuItem(i18n.tr("Duplizieren..."),new SepaTerminUeberweisungNew(true),"edit-copy.png"));
    menu.addItem(ContextMenuItem.SEPARATOR);
    menu.addItem(new ContextMenuItem(i18n.tr("Terminüberweisungen abrufen..."),new KontoFetchSepaTerminUeberweisungen(),"mail-send-receive.png"));
    menu.addItem(ContextMenuItem.SEPARATOR);
    menu.addItem(new CheckedSingleContextMenuItem(i18n.tr("Drucken..."),new Action()
    {
      /**
       * @see de.willuhn.jameica.gui.Action#handleAction(java.lang.Object)
       */
      @Override
      public void handleAction(Object context) throws ApplicationException
      {
        new Print().handleAction(new PrintSupportSepaTerminUeberweisung((SepaTerminUeberweisung) context));
      }
    },"document-print.png"));
    table.setContextMenu(menu);
    table.setRememberOrder(true);
    table.setRememberColWidths(true);
    table.paint(this.getParent());
    Application.getMessagingFactory().registerMessageConsumer(this.consumer);
  }

  /**
   * @see de.willuhn.jameica.gui.AbstractView#unbind()
   */
  @Override
  public void unbind() throws ApplicationException
  {
    Application.getMessagingFactory().unRegisterMessageConsumer(this.consumer);
    super.unbind();
  }
}
