package de.willuhn.jameica.hbci.server.hbci;

import java.sql.Date;
import java.util.Arrays;
import java.util.Properties;

import org.junit.Assert;
import org.junit.Test;
import org.kapott.hbci.GV_Result.GVRTermUebList.Entry;
import org.kapott.hbci.status.HBCIRetVal;
import org.kapott.hbci.status.HBCIStatus;
import org.kapott.hbci.structures.Konto;
import org.kapott.hbci.structures.Value;

public class TestSepaTerminListSupport
{
  @Test
  public void validatesOrderIdsAndAnonymousEntries()
  {
    Entry first = entry(" 123 ");
    Entry second = entry("9999999999");
    Properties raw = response("123",null);
    Assert.assertEquals(Arrays.asList("content","content_2"),
        SepaTerminListSupport.prefixes(new Entry[] {first,second},raw));
    Assert.assertNull(SepaTerminListSupport.normalizedID(" 9999999999 "));
  }

  @Test
  public void rejectsIncompleteOrAmbiguousResponses()
  {
    Entry first = entry("123");
    Entry second = entry("456");
    Properties incomplete = response("123","456");
    incomplete.remove("content_2.sepapain");
    Assert.assertThrows(IllegalArgumentException.class,
        () -> SepaTerminListSupport.prefixes(new Entry[] {first,second},incomplete));
    Properties mismatched = response("123","456");
    mismatched.setProperty("content_2.orderid","123");
    Assert.assertThrows(IllegalArgumentException.class,
        () -> SepaTerminListSupport.prefixes(new Entry[] {first,second},mismatched));
    second.orderid = "123";
    Assert.assertThrows(IllegalArgumentException.class,
        () -> SepaTerminListSupport.prefixes(new Entry[] {first,second},mismatched));
  }

  @Test
  public void anonymousFingerprintIsStableAndDistinguishesFields()
  {
    Entry first = entry(null);
    Entry equivalent = entry(null);
    equivalent.value = new Value("12.300","EUR");
    Assert.assertEquals(SepaTerminListSupport.anonymousKey(first),SepaTerminListSupport.anonymousKey(equivalent));
    equivalent.usage[0] = "different";
    Assert.assertNotEquals(SepaTerminListSupport.anonymousKey(first),SepaTerminListSupport.anonymousKey(equivalent));
    equivalent = entry(null);
    equivalent.other.name = "ab";
    equivalent.other.iban = "c";
    first.other.name = "a";
    first.other.iban = "bc";
    Assert.assertNotEquals(SepaTerminListSupport.anonymousKey(first),SepaTerminListSupport.anonymousKey(equivalent));
  }

  @Test
  public void rejectsPartialAndFailedStatuses()
  {
    HBCIStatus status = new HBCIStatus();
    status.addRetVal(new HBCIRetVal(null,null,null,"0020","ok",null));
    Assert.assertTrue(SepaTerminListSupport.isCompleteStatus(status));
    status.addRetVal(new HBCIRetVal(null,null,null,"3040","partial",null));
    Assert.assertFalse(SepaTerminListSupport.isCompleteStatus(status));
    status = new HBCIStatus();
    status.addRetVal(new HBCIRetVal(null,null,null,"3956","partial",null));
    Assert.assertFalse(SepaTerminListSupport.isCompleteStatus(status));
    status = new HBCIStatus();
    status.addRetVal(new HBCIRetVal(null,null,null,"9000","error",null));
    Assert.assertFalse(SepaTerminListSupport.isCompleteStatus(status));
    Assert.assertFalse(SepaTerminListSupport.isCompleteStatus(null));
  }

  private static Entry entry(String id)
  {
    Entry entry = new Entry();
    entry.orderid = id;
    entry.other = new Konto();
    entry.other.name = "Recipient";
    entry.other.iban = "DE123";
    entry.other.bic = "BANK";
    entry.value = new Value("12.30","EUR");
    entry.date = Date.valueOf("2026-10-01");
    entry.usage = new String[] {"Purpose"};
    return entry;
  }

  private static Properties response(String first, String second)
  {
    Properties raw = new Properties();
    raw.setProperty("content.sepapain","one");
    raw.setProperty("content_2.sepapain","two");
    if (first != null)
      raw.setProperty("content.orderid",first);
    if (second != null)
      raw.setProperty("content_2.orderid",second);
    return raw;
  }
}
