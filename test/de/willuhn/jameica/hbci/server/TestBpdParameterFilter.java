package de.willuhn.jameica.hbci.server;

import org.junit.Assert;
import org.junit.Test;

public class TestBpdParameterFilter
{
  @Test
  public void cachesScheduledTransferParameters()
  {
    for (String job : new String[] {"TermUebSEPAList", "TermUebSEPAEdit", "TermUebSEPADel"})
    {
      Assert.assertTrue(DBPropertyUtil.Prefix.BPD.accepts("Params_82." + job + "Par1.SegHead.version"));
      Assert.assertTrue(DBPropertyUtil.Prefix.BPD.accepts("Params_82." + job + "Par1.Par" + job + ".maxnum"));
    }
  }

  @Test
  public void retainsExistingFilterBehavior()
  {
    Assert.assertTrue(DBPropertyUtil.Prefix.BPD.accepts("Params_1.DauerSEPAEditPar1.SegHead.version"));
    Assert.assertFalse(DBPropertyUtil.Prefix.BPD.accepts("Params_1.UnknownPar1.SegHead.version"));
    Assert.assertTrue(DBPropertyUtil.Prefix.META.accepts("arbitrary"));
  }
}
