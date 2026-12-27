package org.microcore.genesis.lab;
import android.app.Activity;
import android.os.Bundle;
public final class DtcReferenceActivity extends ThemedActivity {
 private DtcReferencePane pane;
 @Override public void onCreate(Bundle b){super.onCreate(b);Bundle state=b==null?new Bundle():b.getBundle("pane");if(state==null)state=new Bundle();if(b==null)state.putString("query",getIntent().getStringExtra("query"));pane=new DtcReferencePane(this,state,this::finish);android.view.View root=pane.create();setContentView(root);root.requestApplyInsets();}
 @Override protected void onSaveInstanceState(Bundle b){if(pane!=null)b.putBundle("pane",pane.save());super.onSaveInstanceState(b);}
 @Override protected void onDestroy(){if(pane!=null)pane.close();super.onDestroy();}
}
