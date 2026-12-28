package com.waxy.manager;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class TransferTest {
    public static void main(String[] args)throws Exception{
        File f=File.createTempFile("waxy-transfer",".apk");try{
            String h=Net.copy(new ByteArrayInputStream(new byte[]{97,98,99}),f,3,new AtomicBoolean(),(n,t)->{});
            if(!h.equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")||f.length()!=3)throw new AssertionError("Digest mismatch");
            boolean failed=false;try{Net.copy(new ByteArrayInputStream(new byte[]{1,2}),f,3,new AtomicBoolean(),(n,t)->{});}catch(IOException e){failed=true;}if(!failed)throw new AssertionError("Incomplete accepted");
            failed=false;try{Net.copy(new ByteArrayInputStream(new byte[]{1}),f,1,new AtomicBoolean(true),(n,t)->{});}catch(InterruptedIOException e){failed=true;}if(!failed)throw new AssertionError("Cancel not handled");
            failed=false;try{Net.https("http://example.org");}catch(IOException e){failed=true;}if(!failed)throw new AssertionError("HTTP accepted");
            failed=false;try{Net.https("https://user:pass@example.org");}catch(IOException e){failed=true;}if(!failed)throw new AssertionError("Credentials accepted");
            if(!Github.repo("https://github.com/Howaitorufu/WaxyTV.git").equals("Howaitorufu/WaxyTV"))throw new AssertionError("Repo normalization");
            failed=false;try{Github.repo("https://evil.com/Howaitorufu/WaxyTV");}catch(IllegalArgumentException e){failed=true;}if(!failed)throw new AssertionError("Wrong repo host");
            System.out.println("Transfer/URL/repo: 7 tests passed");
        }finally{f.delete();}
    }
}
