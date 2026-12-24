package org.microcore.genesis.lab;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

final class RegistryQueryEpochTest {
    private static void await(CountDownLatch latch) {
        try {if(!latch.await(5,TimeUnit.SECONDS))throw new AssertionError("timeout");}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
    }
    public static void main(String[] args)throws Exception{
        RegistryQueryEpoch epoch=new RegistryQueryEpoch();
        ExecutorService io=Executors.newSingleThreadExecutor();
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        AtomicInteger verifications=new AtomicInteger(),reads=new AtomicInteger();
        try{
            int first=epoch.advance();
            Future<?> running=io.submit(()->{
                if(!epoch.isCurrent(first))return;
                verifications.incrementAndGet();entered.countDown();await(release);
                if(epoch.isCurrent(first))reads.incrementAndGet();
            });
            await(entered);
            int superseded=epoch.advance();
            Future<?> queued=io.submit(()->{
                if(!epoch.isCurrent(superseded))return;
                verifications.incrementAndGet();reads.incrementAndGet();
            });
            int latest=epoch.advance();
            Future<?> current=io.submit(()->{
                if(!epoch.isCurrent(latest))return;
                verifications.incrementAndGet();
                if(epoch.isCurrent(latest))reads.incrementAndGet();
            });
            release.countDown();
            running.get(5,TimeUnit.SECONDS);queued.get(5,TimeUnit.SECONDS);current.get(5,TimeUnit.SECONDS);
            if(verifications.get()!=2||reads.get()!=1)throw new AssertionError("obsolete search did IO");
            epoch.advance(); // close or newly typed query invalidates even the latest response
            if(epoch.isCurrent(latest))throw new AssertionError("late response accepted");
            System.out.println("RegistryQueryEpochTest passed: queued query skipped, stale verified query stopped, latest retained");
        }finally{release.countDown();io.shutdownNow();}
    }
}
