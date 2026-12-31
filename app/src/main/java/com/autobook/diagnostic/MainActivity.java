package com.autobook.diagnostic;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class MainActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    private final int INK=Color.rgb(27,49,46), MUTED=Color.rgb(92,110,105), BG=Color.rgb(247,249,247), GREEN=Color.rgb(39,103,95);
    private LinearLayout root, list;
    private TextView status, sources;
    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private TextView text(String s,float size,int color,boolean bold) {
        TextView v=new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color);
        if(bold) v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        v.setLineSpacing(dp(2),1); return v;
    }
    private LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private void add(LinearLayout l, View v, int top) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.topMargin=dp(top); l.addView(v,p);
    }
    private GradientDrawable bg(int color,int border) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(14));
        if(border!=0)d.setStroke(dp(1),border); return d;
    }
    private LinearLayout card() { LinearLayout l=column(); l.setPadding(dp(16),dp(14),dp(16),dp(14)); l.setBackground(bg(Color.WHITE,Color.rgb(221,230,225))); return l; }
    private Button button(String label, Runnable action) {
        Button b=new Button(this); b.setText(label); b.setAllCaps(false); b.setTextColor(GREEN); b.setTextSize(15);
        b.setOnClickListener(v->action.run()); return b;
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        root=column(); root.setPadding(dp(18),dp(18),dp(18),dp(24)); scroll.addView(root);
        if(Build.VERSION.SDK_INT>=30) scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
            root.setPadding(dp(18)+bars.left,dp(18)+bars.top,dp(18)+bars.right,dp(24)+bars.bottom);
            return insets;
        });
        setContentView(scroll);
        add(root,text("自動記帳測試",27,INK,true),0);
        add(root,text("V0.1｜本機診斷，不是正式帳本",13,MUTED,false),4);
        LinearLayout setup=card(); add(root,setup,18);
        add(setup,text("通知接收",18,INK,true),0);
        status=text("",15,GREEN,true); add(setup,status,7);
        add(setup,button("設定通知存取權限",()->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))),7);
        sources=text("",14,MUTED,false); add(setup,sources,5);
        add(setup,button("選擇銀行／付款 App",this::chooseApps),5);
        add(setup,button("發送模擬刷卡通知（NT$350）",this::startSample),5);
        add(setup,text("只讀取你勾選的 App。模擬通知用來確認系統真的有傳入通知；不是消費，也不會上傳。",13,MUTED,false),5);
        LinearLayout results=card(); add(root,results,14);
        add(results,text("接收紀錄",18,INK,true),0);
        add(results,text("保留最近 100 則診斷結果，不保存原始通知。",13,MUTED,false),4);
        list=column(); add(results,list,8);
        add(results,button("清除紀錄",()->new AlertDialog.Builder(this).setTitle("清除全部測試紀錄？")
            .setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->Records.prefs(this).edit().remove("records").apply()).show()),6);
        add(root,text("不要求網路、銀行登入、簡訊讀取或完整卡號。只要在系統關閉通知存取權限，即可停止接收。",13,MUTED,false),14);
        Records.prefs(this).registerOnSharedPreferenceChangeListener(this);
        refresh();
    }
    @Override protected void onResume() { super.onResume(); refresh(); }
    @Override protected void onDestroy() { Records.prefs(this).unregisterOnSharedPreferenceChangeListener(this); super.onDestroy(); }
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String key) { runOnUiThread(this::refresh); }
    private NotificationManager manager() { return (NotificationManager)getSystemService(NOTIFICATION_SERVICE); }
    private boolean granted() { return manager().isNotificationListenerAccessGranted(new ComponentName(this,BankNotificationListener.class)); }
    private void refresh() {
        if(status==null) return;
        status.setText(granted() ? "已授權｜請以模擬通知確認接收" : "尚未授權");
        sources.setText("已選擇 " + Records.allowed(this).size() + " 個通知來源");
        list.removeAllViews();
        JSONArray entries=Records.list(this);
        if(entries.length()==0) { add(list,text("還沒有紀錄。發送模擬通知，或等待下一次正常消費。",14,MUTED,false),8); return; }
        SimpleDateFormat fmt=new SimpleDateFormat("MM/dd HH:mm:ss",Locale.TAIWAN);
        for(int i=0;i<entries.length();i++){
            JSONObject o=entries.optJSONObject(i); if(o==null)continue;
            boolean test=o.optBoolean("test");
            String state=o.optString("state");
            String title=state.equals("MATCH") ? "成功辨識金額" : state.equals("REVIEW") ? "收到｜待確認" : "收到｜非交易或無可辨識內容";
            LinearLayout row=column();
            if(i>0){View line=new View(this); line.setBackgroundColor(Color.rgb(228,232,230)); list.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));}
            add(row,text((test?"模擬測試 · ":"")+title,15,state.equals("MATCH")?GREEN:INK,true),4);
            if(state.equals("MATCH")){
                add(row,text(o.optString("currency")+" "+o.optString("amount"),22,INK,true),4);
                String m=o.optString("merchant"), c=o.optString("last4");
                add(row,text((m.isEmpty()?"商家未辨識":m)+(c.isEmpty()?"":"｜末四碼 "+c),14,MUTED,false),3);
            }
            add(row,text(o.optString("app")+" · "+fmt.format(new Date(o.optLong("time"))),12,MUTED,false),5);
            row.setPadding(0,dp(7),0,dp(10)); add(list,row,0);
        }
    }
    private void chooseApps(){
        Set<String> old=Records.allowed(this);
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        HashMap<String,String> apps=new HashMap<>();
        for(ResolveInfo info:getPackageManager().queryIntentActivities(launcher,0)){
            String pkg=info.activityInfo.packageName;
            if(!pkg.equals(getPackageName())) apps.put(pkg,info.loadLabel(getPackageManager()).toString());
        }
        for(String pkg:old) apps.putIfAbsent(pkg,pkg);
        ArrayList<String> packages=new ArrayList<>(apps.keySet());
        Collator collator=Collator.getInstance(Locale.TAIWAN);
        packages.sort((a,b)->collator.compare(apps.get(a),apps.get(b)));
        String[] labels=new String[packages.size()]; boolean[] checked=new boolean[packages.size()];
        for(int i=0;i<labels.length;i++){String p=packages.get(i);labels[i]=apps.get(p)+"\n"+p;checked[i]=old.contains(p);}
        Set<String> selected=new HashSet<>(old);
        new AlertDialog.Builder(this).setTitle("只勾選交易通知來源")
            .setMultiChoiceItems(labels,checked,(d,i,on)->{if(on)selected.add(packages.get(i));else selected.remove(packages.get(i));})
            .setNegativeButton("取消",null).setPositiveButton("儲存",(d,w)->Records.prefs(this).edit().putStringSet("allowed",selected).apply()).show();
    }
    private void startSample(){
        if(!granted()) {Toast.makeText(this,"請先授權通知存取",Toast.LENGTH_LONG).show();return;}
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},10); return;
        }
        sendSample();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grantResults){
        super.onRequestPermissionsResult(code,permissions,grantResults);
        if(code==10 && grantResults.length>0 && grantResults[0]==PackageManager.PERMISSION_GRANTED)sendSample();
    }
    private void sendSample(){
        manager().createNotificationChannel(new NotificationChannel(Records.CHANNEL,"模擬刷卡測試",NotificationManager.IMPORTANCE_DEFAULT));
        if(!manager().areNotificationsEnabled() || manager().getNotificationChannel(Records.CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE){
            Toast.makeText(this,"本 App 的通知已關閉，請允許通知後再測試",Toast.LENGTH_LONG).show();return;
        }
        String body="信用卡末四碼 1234 消費 NT$ 350 元，商店：測試超商。";
        Notification notification=new Notification.Builder(this,Records.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("模擬刷卡通知（非真實交易）")
            .setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).build();
        manager().notify((int)(System.currentTimeMillis()&0x7fffffff),notification);
        Toast.makeText(this,"已發送；請查看下方接收紀錄",Toast.LENGTH_SHORT).show();
    }
}
