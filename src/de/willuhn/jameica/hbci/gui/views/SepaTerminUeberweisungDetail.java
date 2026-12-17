package de.willuhn.jameica.hbci.gui.views;

import java.rmi.RemoteException;
import java.util.Arrays;
import java.util.Date;

import de.willuhn.jameica.gui.AbstractView;
import de.willuhn.jameica.gui.Action;
import de.willuhn.jameica.gui.GUI;
import de.willuhn.jameica.gui.input.DateInput;
import de.willuhn.jameica.gui.input.DecimalInput;
import de.willuhn.jameica.gui.input.LabelInput;
import de.willuhn.jameica.gui.input.TextInput;
import de.willuhn.jameica.gui.parts.Button;
import de.willuhn.jameica.gui.parts.ButtonArea;
import de.willuhn.jameica.gui.util.Container;
import de.willuhn.jameica.gui.util.SimpleContainer;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.HBCIProperties;
import de.willuhn.jameica.hbci.Settings;
import de.willuhn.jameica.hbci.gui.action.SepaTerminUeberweisungDelete;
import de.willuhn.jameica.hbci.gui.dialogs.SepaTerminUeberweisungConfirm;
import de.willuhn.jameica.hbci.gui.input.BICInput;
import de.willuhn.jameica.hbci.gui.input.IBANInput;
import de.willuhn.jameica.hbci.gui.input.ZweckInput;
import de.willuhn.jameica.hbci.messaging.ObjectChangedMessage;
import de.willuhn.jameica.hbci.messaging.ObjectMessage;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.synchronize.SynchronizeBackend;
import de.willuhn.jameica.hbci.synchronize.SynchronizeEngine;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJob;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungDelete;
import de.willuhn.jameica.hbci.synchronize.jobs.SynchronizeJobSepaTerminUeberweisungEdit;
import de.willuhn.jameica.messaging.Message;
import de.willuhn.jameica.messaging.MessageConsumer;
import de.willuhn.jameica.messaging.QueryMessage;
import de.willuhn.jameica.services.BeanService;
import de.willuhn.jameica.system.Application;
import de.willuhn.util.ApplicationException;
import de.willuhn.util.I18N;
import de.willuhn.util.ProgressMonitor;

/**
 * Detailansicht einer bankseitigen SEPA-Terminüberweisung.
 */
public class SepaTerminUeberweisungDetail extends AbstractView
{
  private static final I18N i18n = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N();
  private volatile boolean pending;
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
      Object object = ((ObjectMessage)message).getObject();
      SepaTerminUeberweisung transfer = (SepaTerminUeberweisung) SepaTerminUeberweisungDetail.this.getCurrentObject();
      if (SepaTerminUeberweisungDetail.this.pending && transfer != null && object instanceof Konto && ((Konto) object).getID().equals(transfer.getKonto().getID()))
      {
        SepaTerminUeberweisungDetail.this.pending = false;
        GUI.startView(SepaTerminUeberweisungList.class,null);
      }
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
  private final MessageConsumer statusConsumer = new MessageConsumer()
  {
    /**
     * @see de.willuhn.jameica.messaging.MessageConsumer#getExpectedMessageTypes()
     */
    @Override
    public Class[] getExpectedMessageTypes()
    {
      return new Class[]{QueryMessage.class};
    }

    /**
     * @see de.willuhn.jameica.messaging.MessageConsumer#handleMessage(de.willuhn.jameica.messaging.Message)
     */
    @Override
    public void handleMessage(Message message)
    {
      Object status = ((QueryMessage)message).getData();
      if (Integer.valueOf(ProgressMonitor.STATUS_ERROR).equals(status) ||
          Integer.valueOf(ProgressMonitor.STATUS_CANCEL).equals(status))
        SepaTerminUeberweisungDetail.this.pending = false;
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
    final SepaTerminUeberweisung selected = (SepaTerminUeberweisung) this.getCurrentObject();
    // Vergleichsbasis beim Anzeigen festhalten, nicht erst beim Absenden laden:
    // ein paralleler lokaler Abruf darf alte Maskenwerte nicht zu vermeintlichen Aenderungen machen.
    final SepaTerminUeberweisung transfer = Settings.getDBService().createObject(SepaTerminUeberweisung.class,selected.getID());
    BeanService service = Application.getBootLoader().getBootable(BeanService.class);
    final SynchronizeEngine engine = service.get(SynchronizeEngine.class);
    final SynchronizeBackend configuredBackend = engine.getBackend(transfer.getKonto());
    final boolean editSupported = configuredBackend != null
        ? configuredBackend.supports(SynchronizeJobSepaTerminUeberweisungEdit.class,transfer.getKonto())
        : engine.supports(SynchronizeJobSepaTerminUeberweisungEdit.class,transfer.getKonto());
    final boolean deleteSupported = configuredBackend != null
        ? configuredBackend.supports(SynchronizeJobSepaTerminUeberweisungDelete.class,transfer.getKonto())
        : engine.supports(SynchronizeJobSepaTerminUeberweisungDelete.class,transfer.getKonto());
    final boolean changeable = editSupported && transfer.canChange();
    GUI.getView().setTitle(i18n.tr("Bankseitige SEPA-Terminüberweisung"));

    final TextInput name = new TextInput(transfer.getGegenkontoName(),HBCIProperties.HBCI_SEPATRANSFER_USAGE_MAXLENGTH);
    final BICInput bic = new BICInput(transfer.getGegenkontoBLZ());
    final IBANInput iban = new IBANInput(transfer.getGegenkontoNummer(),bic);
    final ZweckInput usage = new ZweckInput(transfer.getZweck(),null);
    final DecimalInput amount = new DecimalInput(transfer.getBetrag(),HBCI.DECIMALFORMAT);
    final DateInput date = new DateInput(transfer.getTermin());
    name.setEnabled(changeable);
    iban.setEnabled(changeable);
    bic.setEnabled(changeable);
    usage.setEnabled(changeable);
    amount.setEnabled(changeable);
    date.setEnabled(changeable);

    Container form = new SimpleContainer(this.getParent());
    if (!editSupported || !deleteSupported)
      form.addText(i18n.tr("Nicht alle Funktionen werden laut den gespeicherten Bankdaten für dieses Konto unterstützt."),true);
    form.addLabelPair(i18n.tr("Konto"),new LabelInput(transfer.getKonto().getLongName()));
    form.addLabelPair(i18n.tr("Auftragsnummer"),new LabelInput(transfer.getOrderID()));
    form.addLabelPair(i18n.tr("Empfänger"),name);
    form.addLabelPair(i18n.tr("IBAN"),iban);
    form.addLabelPair(i18n.tr("BIC"),bic);
    form.addLabelPair(i18n.tr("Verwendungszweck"),usage);
    form.addLabelPair(i18n.tr("Betrag"),amount);
    form.addLabelPair(i18n.tr("Ausführungstermin"),date);

    ButtonArea buttons = new ButtonArea();
    Button delete = new Button(i18n.tr("Bei der Bank löschen..."),new Action()
    {
      /**
       * @see de.willuhn.jameica.gui.Action#handleAction(java.lang.Object)
       */
      @Override
      public void handleAction(Object context) throws ApplicationException
      {
        try
        {
          // Auch ungesendete Maskeneingaben gehoeren zu dem Auftrag, den der
          // Nutzer gerade sieht. Nicht stattdessen alte DB-Werte vergleichen.
          Number value = (Number)amount.getValue();
          if (value == null || !Double.isFinite(value.doubleValue()) || value.doubleValue() <= 0)
            throw new ApplicationException(i18n.tr("Bitte einen gültigen Betrag angeben"));
          transfer.setGegenkontoName((String)name.getValue());
          transfer.setGegenkontoNummer((String)iban.getValue());
          transfer.setGegenkontoBLZ((String)bic.getValue());
          transfer.setZweck((String)usage.getValue());
          transfer.setBetrag(value.doubleValue());
          transfer.setTermin((Date)date.getValue());
          new SepaTerminUeberweisungDelete().execute(transfer,() -> SepaTerminUeberweisungDetail.this.pending = true);
        }
        catch (RemoteException e)
        {
          throw new ApplicationException(i18n.tr("Fehler beim Löschen des Auftrags: {0}",e.getMessage()),e);
        }
        catch (ApplicationException e)
        {
          SepaTerminUeberweisungDetail.this.pending = false;
          throw e;
        }
      }
    },null,false,"user-trash-full.png");
    delete.setEnabled(deleteSupported && transfer.canDelete());
    buttons.addButton(delete);
    Button edit = new Button(i18n.tr("Bei der Bank ändern..."),new Action()
    {
      /**
       * @see de.willuhn.jameica.gui.Action#handleAction(java.lang.Object)
       */
      @Override
      public void handleAction(Object context) throws ApplicationException
      {
        try
        {
          String recipient = (String)name.getValue();
          String account = (String)iban.getValue();
          String bank = (String)bic.getValue();
          Number value = (Number)amount.getValue();
          Date executionDate = (Date)date.getValue();
          if (recipient == null || recipient.trim().isEmpty() || account == null || account.trim().isEmpty() ||
              value == null || !Double.isFinite(value.doubleValue()) || value.doubleValue() <= 0 || executionDate == null)
            throw new ApplicationException(i18n.tr("Bitte Empfänger, IBAN, Betrag und Ausführungstermin angeben"));
          HBCIProperties.checkIBAN(account);
          if (bank != null && !bank.trim().isEmpty())
            HBCIProperties.checkBIC(bank);
          HBCIProperties.checkChars(recipient,HBCIProperties.HBCI_SEPA_VALIDCHARS);
          HBCIProperties.checkChars((String)usage.getValue(),HBCIProperties.HBCI_SEPA_VALIDCHARS);
          if (!transfer.canChange())
            throw new ApplicationException(i18n.tr("Die Bank erlaubt das Ändern dieses Auftrags nicht"));
          if (!SepaTerminUeberweisungConfirm.ask(i18n.tr("Diese Terminüberweisung bei der Bank ändern?")))
            return;

          Konto konto = transfer.getKonto();
          SynchronizeBackend backend = engine.getBackend(SynchronizeJobSepaTerminUeberweisungEdit.class,konto);
          SynchronizeJob job = backend.create(SynchronizeJobSepaTerminUeberweisungEdit.class,konto);
          transfer.setGegenkontoName(recipient);
          transfer.setGegenkontoNummer(account);
          transfer.setGegenkontoBLZ(bank);
          transfer.setZweck((String)usage.getValue());
          transfer.setBetrag(value.doubleValue());
          transfer.setTermin(executionDate);
          job.setContext(SynchronizeJob.CTX_ENTITY,transfer);
          SepaTerminUeberweisungDetail.this.pending = true;
          try
          {
            backend.execute(Arrays.asList(job));
          }
          catch (ApplicationException e)
          {
            SepaTerminUeberweisungDetail.this.pending = false;
            throw e;
          }
        }
        catch (RemoteException e)
        {
          throw new ApplicationException(i18n.tr("Fehler beim Ändern des Auftrags: {0}",e.getMessage()),e);
        }
      }
    },null,true,"emblem-important.png");
    edit.setEnabled(changeable);
    buttons.addButton(edit);
    buttons.paint(this.getParent());
    Application.getMessagingFactory().registerMessageConsumer(this.consumer);
    Application.getMessagingFactory().getMessagingQueue(SynchronizeBackend.QUEUE_STATUS).registerMessageConsumer(this.statusConsumer);
  }

  /**
   * @see de.willuhn.jameica.gui.AbstractView#unbind()
   */
  @Override
  public void unbind() throws ApplicationException
  {
    Application.getMessagingFactory().getMessagingQueue(SynchronizeBackend.QUEUE_STATUS).unRegisterMessageConsumer(this.statusConsumer);
    Application.getMessagingFactory().unRegisterMessageConsumer(this.consumer);
    super.unbind();
  }
}
