package org.microcore.genesis.lab;
import android.content.Context;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
/** One pinned-owner cache, app-private and no backup. Worker only. */
final class CatalogLocalCache {
    final CatalogPairPin pin;final CatalogTrustStore trust;final CatalogPartWriter writer;
    final CatalogVerifiedResolver resolver;final CatalogDownloadController download;
    private final CatalogSemanticReadiness semantic;
    private final CatalogFamilyStampCache familyChecks=new CatalogFamilyStampCache(CatalogNativeFileVerifier::stamp);
    private CatalogLocalCache(Context app,CatalogPairPin pin)throws IOException{
        this.pin=pin;
        // Android may expose its app-private directory through a platform alias.
        // Canonicalize only this trusted platform root, never a path from a manifest.
        Path root=app.getNoBackupFilesDir().getCanonicalFile().toPath().resolve("catalog-v1").resolve(pin.owner);
        writer=new CatalogPartWriter(root.resolve("assets"),CatalogNativeFileVerifier.cached(),CatalogPartWriter.FSYNC);
        trust=new CatalogTrustStore(root.resolve("trust"),pin.owner,CatalogReceipt::verify,CatalogPartWriter.FSYNC);
        resolver=new CatalogVerifiedResolver(writer::readable);semantic=new CatalogSemanticReadiness(resolver);
        // Fail closed until actual native socket route binding is verified. Merely observing
        // a Wi-Fi capability cannot guarantee that QUIC uses that network.
        download=new CatalogDownloadController(trust,writer,new CatalogNetworkProbe(app),()->{
            throw new IOException("catalog transport requires verified network binding");
        },semantic);
    }
    static CatalogLocalCache open(Context context)throws IOException{
        Context app=context.getApplicationContext();CatalogPairPin p=CatalogPairPin.read(app);
        return p==null?null:new CatalogLocalCache(app,p);
    }
    CatalogVerifiedResolver.Result family(String id)throws IOException{return resolver.resolveValidated(id,trust.restore(),f->familyChecks.verify(id,f,semantic::familyReady));}
    CatalogOffLookup offLookup(){return new CatalogOffLookup(trust,resolver,new CatalogOffSqliteStats());}
}
