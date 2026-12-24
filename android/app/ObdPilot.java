package org.microcore.genesis.lab;
import java.util.Objects;

/** Read-only, single-owner ELM diagnostic handoff policy. Transport/UI not yet wired. */
final class ObdPilot {
    enum Kind { OK, NO_DATA, UNSUPPORTED, TIMEOUT, CONNECTION, PARSE, CANCELLED, DENIED }
    enum Read { SUPPORTED_PIDS, CURRENT_DTCS, PENDING_DTCS, PERMANENT_DTCS, RPM, SPEED, COOLANT_TEMP }
    interface Session extends AutoCloseable {
        Result read(Read command) throws Exception;
        @Override void close() throws Exception;
    }
    interface Driver { Session openAutomatic() throws Exception; }
    /** Open failure may be marked retryable only after the driver has verified transport release. */
    static final class ReleasedOpenFailure extends Exception {
        ReleasedOpenFailure(String message){super(message);}
    }
    interface Cancellation { boolean cancelled(); }
    static final class Result {
        final Kind kind;
        final String value, driver;
        final boolean fallback;
        Result(Kind kind, String value) { this(kind,value,"",false); }
        Result(Kind kind,String value,String driver,boolean fallback) {
            this.kind=Objects.requireNonNull(kind);
            this.value=value==null?"":value;
            this.driver=driver;
            this.fallback=fallback;
        }
    }
    private final Driver primary, reserve;
    ObdPilot(Driver primary,Driver reserve) {
        this.primary=Objects.requireNonNull(primary);
        this.reserve=Objects.requireNonNull(reserve);
    }
    /** Must be used on a single bounded worker. Driver.close must release synchronously. */
    synchronized Result read(Read command,Cancellation cancelled) {
        Objects.requireNonNull(command); Objects.requireNonNull(cancelled);
        Result first=attempt(primary,"pires",false,command,cancelled);
        if(cancelled.cancelled())return new Result(Kind.CANCELLED,"");
        if(first.kind!=Kind.PARSE&&first.kind!=Kind.TIMEOUT&&first.kind!=Kind.CONNECTION)return first;
        // attempt returns CONNECTION on open/read error only after the owned session closed.
        // Failed close is DENIED, so the reserve never opens with an uncertain active transport.
        return attempt(reserve,"tomiwa",true,command,cancelled);
    }
    private Result attempt(Driver driver,String name,boolean fallback,Read command,Cancellation cancelled) {
        if(cancelled.cancelled())return new Result(Kind.CANCELLED,"",name,fallback);
        Session owned=null;
        Result result;
        try {
            owned=Objects.requireNonNull(driver.openAutomatic());
            if(cancelled.cancelled())result=new Result(Kind.CANCELLED,"");
            else result=Objects.requireNonNull(owned.read(command));
        } catch(SecurityException e){result=new Result(Kind.DENIED,"");}
          catch(ReleasedOpenFailure e){result=new Result(Kind.CONNECTION,"");}
          catch(Exception e){result=new Result(owned==null?Kind.DENIED:Kind.CONNECTION,"");}
        if(owned!=null)try{owned.close();}catch(Exception e){return new Result(Kind.DENIED,"",name,fallback);}
        if(cancelled.cancelled())return new Result(Kind.CANCELLED,"",name,fallback);
        return new Result(result.kind,result.kind==Kind.OK?result.value:"",name,fallback);
    }
}
