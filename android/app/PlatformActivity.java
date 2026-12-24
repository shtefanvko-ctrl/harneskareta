package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Native platform entry. A QR/domain identifies a source, not a permission to navigate its website. */
public final class PlatformActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String domain = getIntent().getStringExtra("domain");
        String host = PlatformPolicy.host("https://" + domain + "/");
        if (domain == null || host == null || !host.equals(domain)) { finish(); return; }
        if (CatalogStore.KARETA.equals(host)) {
            startActivity(new Intent(this,CatalogActivity.class).putExtra("catalog_section",-1));
            finish();
            return;
        }

        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACK);
        pad(root,16,12);
        add(root,sectionHeader(this,host,"Источник данных MicroCore",this::finish),0);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        surface(card,PAPER,18,BORDER,false);
        pad(card,14,12);
        TextView title=label(this,"Каталог пока не подключён",18,INK,true);
        title.setAccessibilityHeading(true);
        add(card,title,0);
        add(card,label(this,"Площадка сохранена. Когда появится подтверждённый источник данных, её карточки будут отображаться здесь, внутри KARETA.KZ.",14,MUTED,false),6);
        add(root,card,12);
        root.setOnApplyWindowInsetsListener((v,insets) -> {
            v.setPadding(dp(this,16)+insets.getSystemWindowInsetLeft(),dp(this,12)+insets.getSystemWindowInsetTop(),
                dp(this,16)+insets.getSystemWindowInsetRight(),dp(this,12)+insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        root.requestApplyInsets();
    }
}
