package io.recall.voice;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.*;
import android.widget.*;
import java.util.*;
import static io.recall.voice.Reviews.*;

public class Main extends Activity {
    static final int INK=0xff103932, TEAL=0xff07584f, MUTED=0xff506961, MINT=0xffc0f4d4, PAPER=0xfff4f6ef, WHITE=Color.WHITE;
    LinearLayout root,deck;
    EditText front,back;
    TextView status,hint,large;
    ScrollView scroll;
    Handler handler=new Handler(Looper.getMainLooper());
    Runnable tick=new Runnable(){public void run(){render();handler.postDelayed(this,30000);}};
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable box(int color,int radius){
        GradientDrawable b=new GradientDrawable(); b.setCornerRadius(dp(radius)); b.setColor(color);return b;
    }
    <T extends View> T add(LinearLayout parent,T v,int gap){
        boolean row=parent.getOrientation()==LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(row?0:-1,-2,row?1:0);
        if(row)p.leftMargin=dp(gap);else p.topMargin=dp(gap);
        parent.addView(v,p); return v;
    }
    LinearLayout panel(LinearLayout parent,int color,int gap){
        LinearLayout p=new LinearLayout(this); p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(18),dp(16),dp(18),dp(16));p.setBackground(box(color,22));
        return add(parent,p,gap);
    }
    TextView label(LinearLayout parent,String text,int size,int color,boolean bold,int gap){
        TextView t=new TextView(this);t.setText(text);t.setTextColor(color);t.setTextSize(size);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",0));
        return add(parent,t,gap);
    }
    TextView button(LinearLayout parent,String text,int bg,int fg,int gap,View.OnClickListener click){
        TextView b=label(parent,text,16,fg,true,gap);
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(50));b.setPadding(dp(6),dp(8),dp(6),dp(8));
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x26000000),box(bg,15),null));
        b.setOnClickListener(click);b.setFocusable(true);return b;
    }
    EditText field(LinearLayout p,String name,String placeholder,int id){
        label(p,name,12,TEAL,true,10).setLetterSpacing(.1f);
        EditText e=new EditText(this);e.setId(id);e.setHint(placeholder);e.setTextSize(17);
        e.setTextColor(INK);e.setHintTextColor(0xff63756f);e.setMinHeight(dp(48));e.setMaxLines(5);
        e.setInputType(0x24001);e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        return add(p,e,0);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        scroll=new ScrollView(this);scroll.setBackgroundColor(PAPER);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;
        });
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(14),dp(20),dp(40));root.setFocusableInTouchMode(true);
        scroll.addView(root);setContentView(scroll);
        label(root,"Recall",34,INK,true,0);
        status=label(root,"",15,TEAL,true,0);status.setGravity(Gravity.CENTER_VERTICAL);status.setMinHeight(dp(48));
        status.setOnClickListener(v->notifications());
        large=button(root,"",MINT,INK,0,v->configureLarge());
        LinearLayout hero=panel(root,TEAL,6);
        label(hero,"Speak both sides",23,WHITE,true,0);
        label(hero,"“Question, what is the capital of Australia? Answer, Canberra.”",17,0xffddf4e9,false,6);
        TextView mic=button(hero,"Dictate card",MINT,INK,14,v->{
            if(front.length()+back.length()>0)new AlertDialog.Builder(this).setMessage("Replace this draft with a new recording?").setPositiveButton("Dictate",(d,w)->speak()).setNegativeButton("Cancel",null).show();
            else speak();
        });
        mic.setCompoundDrawablesWithIntrinsicBounds(R.drawable.wave,0,0,0);
        mic.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(INK));
        LinearLayout form=panel(root,WHITE,14);
        front=field(form,"FRONT","Your question",101);
        back=field(form,"BACK","Your answer",102);
        hint=label(form,"Say “answer” between the two sides.",14,MUTED,false,6);
        button(form,"Save card",TEAL,WHITE,12,v->save());
        deck=new LinearLayout(this);deck.setOrientation(LinearLayout.VERTICAL);add(root,deck,22);
    }
    void speak(){
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-US")
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"Question … Answer …");
        try {startActivityForResult(i,8);} catch(ActivityNotFoundException|SecurityException e){toast("No speech service available. Type both sides below.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=8 || result!=RESULT_OK || data==null)return;
        ArrayList<String> texts=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if(texts==null||texts.isEmpty()){toast("No speech detected");return;}
        String[] pair=Logic.parse(texts.get(0));
        front.setText(pair[0]);back.setText(pair[1]);
        hint.setText(pair[0].length()>500||pair[1].length()>500?"Text shortened to 500 characters per side. Check before saving.":pair[1].isEmpty()?"No divider detected. Edit both sides or try again.":"Check both sides before saving.");
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void save(){
        String f=front.getText().toString().trim(),b=back.getText().toString().trim();
        if(f.isEmpty()||b.isEmpty()){toast("Add both a question and an answer");return;}
        new Card(f,b).save(this);front.setText("");back.setText("");root.requestFocus();
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);
        hint.setText("Say “answer” between the two sides.");
        refresh(this);render();
        if(!enabled(this))notifications();else toast("Saved. First review in about a minute.");
    }
    void configureLarge(){
        boolean on=Reviews.large(this);
        AlertDialog.Builder prompt=new AlertDialog.Builder(this).setTitle("Centre card")
            .setMessage("When a review is due, Recall can display a large card while the phone is locked. Anyone can flip or rate it. Android requires display over other apps access. Keep notifications enabled as a fallback.")
            .setNeutralButton("Preview",(d,w)->startActivity(new Intent(this,LockCard.class).putExtra("demo",true)))
            .setNegativeButton("Close",null)
            .setPositiveButton(on?"Turn off":"Turn on",(d,w)->{
                getSharedPreferences("prefs",0).edit().putBoolean("large",!on).apply();
                if(!on && !Settings.canDrawOverlays(this)){
                    try {startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,android.net.Uri.parse("package:"+getPackageName())));}
                    catch(ActivityNotFoundException e){toast("Allow display over other apps for Recall in Settings.");}
                }
                refresh(this);render();
            });
        prompt.show();
    }
    void notifications(){
        new AlertDialog.Builder(this).setTitle("Lock-screen reviews")
            .setMessage("Recall shows your questions and revealed answers to anyone who can see your screen. Expand the notification to review. Later or swiping postpones a card by an hour.\n\nAllow notifications and lock-screen content in Android settings. Some phones may require unlocking.")
            .setPositiveButton(enabled(this)?"Settings":"Enable",(d,w)->{
                if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0 && !getPreferences(0).getBoolean("asked",false)){
                    getPreferences(0).edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);
                }else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
            }).setNegativeButton("Close",null).show();
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);refresh(this);render();}
    @Override protected void onResume(){super.onResume();refresh(this);tick.run();}
    @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
    void render(){
        large.setText(Reviews.large(this)?"Centre card on   ·   Preview  ›":"Set up centre card  ›");
        status.setText(enabled(this)?"Review notifications on   •   Settings  ›":"Enable lock-screen reviews  ›");
        deck.removeAllViews();
        List<Card> cards=cards(this);
        label(deck,"My cards  ·  "+cards.size(),22,INK,true,0);
        if(cards.isEmpty()) label(deck,"Your first card will be due about a minute after you save it.",15,MUTED,false,6);
        for(Card card:cards){
            LinearLayout tile=panel(deck,WHITE,10);
            long wait=card.due-System.currentTimeMillis();
            String time=android.text.format.DateUtils.formatDateTime(this,card.due,17);
            label(tile,wait<=0?"DUE NOW":wait<=60000?"DUE IN ABOUT A MINUTE":"NEXT  ·  "+time,13,TEAL,true,0);
            label(tile,card.front,18,INK,true,6);
            LinearLayout row=add(tile,new LinearLayout(this),10);
            button(row,"Review",MINT,INK,0,v->review(card));
            button(row,"Delete",PAPER,MUTED,8,v->new AlertDialog.Builder(this).setTitle("Delete this card?").setMessage(card.front)
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                    db(this).edit().remove(card.id).apply();refresh(this);render();
                }).show());
        }
    }
    void review(Card card){
        new AlertDialog.Builder(this).setTitle("Question").setMessage(card.front).setPositiveButton("Reveal",(d,w)->{
            String[] choices=GRADES.clone();
            for(int i=0;i<4;i++){
                int n=Logic.days(card.interval,choices[i]);
                choices[i]+="   ·   "+(n==0?"10 minutes":n==1?"1 day":n+" days");
            }
            new AlertDialog.Builder(this).setTitle("Answer").setMessage(card.back)
                .setPositiveButton("Rate recall",(a,b)->new AlertDialog.Builder(this).setTitle("When to review again")
                .setItems(choices,(dialog,index)->{grade(this,card,GRADES[index]);render();}).show()).show();
        }).setNegativeButton("Close",null).show();
    }
}
