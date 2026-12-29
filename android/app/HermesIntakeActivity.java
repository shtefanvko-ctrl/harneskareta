package org.microcore.genesis.lab;
import android.os.Bundle;
import android.content.Intent;
import android.view.View;
import android.view.Gravity;
import android.widget.*;
import java.util.ArrayList;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Local anamnesis before car selection. No network, permission request, persistence or diagnosis. */
public final class HermesIntakeActivity extends ThemedActivity {
 private EditText description;private ScrollView scroll;private int symptoms;private HermesTiming timing=HermesTiming.NOTHING;private KaretaModal vehicleChoice;
 private boolean choosing;
 @Override protected void onCreate(Bundle state){
  super.onCreate(state);symptoms=state==null?0:HermesSymptoms.clean(state.getInt("symptoms"));timing=state==null?HermesTiming.NOTHING:HermesTiming.parse(state.getString("symptom_timing"));
  LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);LivePalette.fill(body,BACK);
  scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(0,dp(this,8),0,dp(this,16));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
  body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  TextView title=label(this,"Гермес · диагностика",24,INK,true);title.setAccessibilityHeading(true);pad(title,12,4);add(content,title,0);
  TextView note=label(this,"Опиши проблему или отметь симптомы. Это твои наблюдения, не диагноз ЭБУ.",13,MUTED,false);pad(note,12,4);add(content,note,0);
  description=new EditText(this);description.setTextSize(16);description.setMinHeight(dp(this,105));description.setGravity(Gravity.TOP|Gravity.START);description.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);description.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);description.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(HermesIntakeText.MAX)});description.setSaveEnabled(false);description.setHint("Что произошло? Можно использовать диктовку клавиатуры.");description.setContentDescription("Описание проблемы для Гермеса");LivePalette.text(description,INK);LivePalette.hint(description,MUTED);pad(description,12,9);DashboardSurface.card(description,14,false);
  if(state!=null)description.setText(HermesIntakeText.clean(state.getString("description")));add(content,description,6);
  add(content,new HermesSymptomsPane(this,symptoms,timing,mask->symptoms=mask,value->timing=value).view(),6);
  TextView connect=label(this,"Подключить ELM327 · выбрать автомобиль",16,ACCENT,true);pad(connect,12,9);connect.setGravity(Gravity.CENTER);connect.setMinHeight(dp(this,52));DashboardSurface.card(connect,14,true);connect.setFocusable(true);connect.setOnClickListener(v->chooseVehicle());
  boolean pin=FirstAccessLayout.pinActions(getResources().getConfiguration().screenWidthDp,getResources().getConfiguration().screenHeightDp,getResources().getConfiguration().fontScale);
  if(!pin)add(content,connect,8);
  TextView scope=label(this,"До подключения ЭБУ выводы не подтверждены. Описание остаётся в этом сеансе, в историю сохраняется только отдельно подтверждённый отчёт ЭБУ.",12,MUTED,false);pad(scope,12,4);add(content,scope,0);
  TextView archive=label(this,"Поиск по справочникам",14,ACCENT,true);archive.setGravity(Gravity.CENTER);archive.setMinHeight(dp(this,48));archive.setFocusable(true);DashboardSurface.card(archive,14,true);archive.setOnClickListener(v->leave("search"));add(content,archive,8);
  LinearLayout back=new LinearLayout(this);back.setGravity(Gravity.CENTER);MenuSurface.flatControl(back);back.setFocusable(true);back.setContentDescription("Назад");back.setOnClickListener(v->finish());HomeStyle.Icon arrow=new HomeStyle.Icon(this,"chevron",ACCENT);arrow.setRotation(180f);back.addView(arrow,new LinearLayout.LayoutParams(dp(this,32),dp(this,32)));LinearLayout.LayoutParams backLp=new LinearLayout.LayoutParams(dp(this,48),dp(this,48));backLp.gravity=Gravity.RIGHT;
  if(pin){LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER_VERTICAL);pad(footer,12,4);LivePalette.fill(footer,BACK);LinearLayout.LayoutParams primary=new LinearLayout.LayoutParams(0,-2,1);primary.rightMargin=dp(this,8);footer.addView(connect,primary);footer.addView(back,new LinearLayout.LayoutParams(dp(this,48),dp(this,48)));body.addView(footer,new LinearLayout.LayoutParams(-1,-2));}else body.addView(back,backLp);
  body.setOnApplyWindowInsetsListener((v,insets)->{ThemeStore.protectNavigation(v,insets);int l=insets.getSystemWindowInsetLeft(),t=insets.getSystemWindowInsetTop(),r=insets.getSystemWindowInsetRight(),b=insets.getSystemWindowInsetBottom();if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());l=safe.left;t=safe.top;r=safe.right;b=safe.bottom;}v.setPadding(l,t,r,b);return insets.consumeSystemWindowInsets();});body.setFocusableInTouchMode(true);body.requestFocus();setContentView(body);body.requestApplyInsets();
  if(state!=null){int y=Math.max(0,state.getInt("scroll"));scroll.post(()->scroll.scrollTo(0,y));}
 }
 private WorldRegistry registry() throws org.json.JSONException {return WorldRegistry.decode(getSharedPreferences("private_world_v1",MODE_PRIVATE).getString("registry",null));}
 private void chooseVehicle(){
  if(choosing||isFinishing()||isDestroyed())return;
  final ArrayList<WorldRegistry.Item> cars=new ArrayList<>();
  try{for(WorldRegistry.Item car:registry().items)if("garage".equals(car.category))cars.add(car);}catch(Exception invalid){Toast.makeText(this,"Локальный гараж недоступен. Данные не изменены.",Toast.LENGTH_SHORT).show();return;}
  if(vehicleChoice==null)vehicleChoice=new KaretaModal(this);
  if(cars.isEmpty()){vehicleChoice.show("car","Для ELM нужен автомобиль","Вы можете продолжать отмечать симптомы. Чтобы добавить автомобиль, откройте гараж; этот черновик не переносится.",new KaretaModal.Action("car","Открыть мой гараж","Назад к автомобилям",()->leave("garage")));return;}
  KaretaModal.Action[] choices=new KaretaModal.Action[cars.size()];
  for(int i=0;i<cars.size();i++){WorldRegistry.Item car=cars.get(i);choices[i]=new KaretaModal.Action("car",car.title,car.detail,()->diagnose(car.id));}
  vehicleChoice.show("car","Выберите автомобиль","OBD-II только чтение; подключение после отдельного действия.",choices);
 }
 private void diagnose(String id){
  if(choosing||isFinishing()||isDestroyed())return;
  try{WorldRegistry.Item car=registry().get(id);if(car==null||!"garage".equals(car.category))return;}
  catch(Exception invalid){return;}
  HermesObservation observation=HermesObservation.decode(HermesObservation.VERSION,symptoms,timing.code,description.getText().toString());
  if(observation==null)return;choosing=true;
  // No automatic Bluetooth request. The existing ELM button controls connection.
  Intent i=new Intent(this,ObdActivity.class);
  i.putExtra("car_id",id);i.putExtra("hermes_observation_version",HermesObservation.VERSION);i.putExtra("intake_mask",observation.mask);i.putExtra("intake_timing",observation.timing.code);i.putExtra("intake_text",observation.text);startActivity(i);
 }
 private void leave(String action){
  if(choosing||isFinishing()||isDestroyed())return;
  // Never pass the user's free text to the catalog or other screen.
  setResult(RESULT_OK,new Intent().putExtra("hermes_action",action));finish();
 }
 @Override protected void onResume(){super.onResume();choosing=false;}
 @Override protected void onSaveInstanceState(Bundle b){b.putInt("symptoms",symptoms);b.putString("symptom_timing",timing.code);b.putString("description",HermesIntakeText.clean(description.getText().toString()));b.putInt("scroll",scroll.getScrollY());super.onSaveInstanceState(b);}
 @Override protected void onStop(){if(vehicleChoice!=null)vehicleChoice.dismiss();super.onStop();}
 @Override protected void onDestroy(){if(vehicleChoice!=null)vehicleChoice.dismiss();super.onDestroy();}
}
