package io.recall.voice;

import android.app.*;
import android.os.Bundle;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.List;
import static io.recall.voice.Reviews.*;
import static io.recall.voice.Main.*;

public class LockCard extends Activity {
    Card card;
    boolean demo,answer,busy;
    LinearLayout face;
    ScrollView scroll;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable fill(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    LinearLayout column(){
        LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    TextView text(LinearLayout parent,String str,int size,int color,boolean bold,int height){
        TextView t=new TextView(this);t.setText(str);t.setTextSize(size);t.setGravity(Gravity.CENTER);
        t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",0));
        parent.addView(t,-1,height==0?-2:dp(height));return t;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(android.os.Build.VERSION.SDK_INT>=27)setShowWhenLocked(true);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        demo=getIntent().getBooleanExtra("demo",false);
        if(demo)card=new Card("What is the capital of Australia?","Canberra");
        else {
            List<Card> all=cards(this);
            if(all.isEmpty()||all.get(0).due>System.currentTimeMillis()||!large(this)){finish();return;}
            card=all.get(0);
        }
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setBackgroundColor(0x59051620);
        LinearLayout page=column();page.setPadding(dp(18),dp(44),dp(18),dp(44));
        scroll.addView(page);setContentView(scroll);
        TextClock clock=new TextClock(this);clock.setFormat12Hour("h:mm");clock.setFormat24Hour("HH:mm");
        clock.setTextSize(52);clock.setTextColor(WHITE);clock.setTypeface(Typeface.create("sans-serif-light",0));
        page.addView(clock);
        TextClock date=new TextClock(this);date.setFormat12Hour("EEEE, MMMM d");date.setFormat24Hour("EEEE, MMMM d");
        date.setTextColor(WHITE);date.setTextSize(16);page.addView(date);
        face=column();face.setCameraDistance(dp(2200));face.setElevation(dp(8));
        face.setPadding(dp(14),dp(16),dp(14),dp(18));
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels-dp(36),dp(464)),-2);
        layout.topMargin=dp(32);page.addView(face,layout);
        face.setOnClickListener(v->flip());
        drawFace();
        TextView later=text(page,demo?"Close preview":"Remind me in 1 hour",16,WHITE,true,64);
        later.setOnClickListener(v->rate("Later"));
        text(page,demo?"Preview  •  Ratings won’t be saved":"Phone stays locked",13,0xffdae3ee,false,20);
    }
    void flip(){
        if(busy)return;
        busy=true;
        face.animate().rotationY(90).setDuration(135).withEndAction(()->{
            answer=!answer;drawFace();face.setRotationY(-90);
            face.animate().rotationY(0).setDuration(165).withEndAction(()->busy=false).start();
        }).start();
    }
    void drawFace(){
        face.removeAllViews();face.setBackground(fill(answer?0xfff7fbf5:0xfffafff8,28));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6),0,0,0);face.addView(header,-1,dp(46));
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.mark);header.addView(logo,dp(30),dp(30));
        TextView brand=text(header,"  Recall",18,INK,true,42);brand.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        brand.setLayoutParams(new LinearLayout.LayoutParams(0,dp(42),1));
        TextView close=text(header,"×",25,MUTED,false,44);close.setWidth(dp(44));close.setLayoutParams(new LinearLayout.LayoutParams(dp(44),dp(44)));
        close.setContentDescription("Close card");close.setOnClickListener(v->finish());
        TextView type=text(face,answer?"ANSWER":"QUESTION",12,TEAL,true,46);type.setLetterSpacing(.15f);
        String content=answer?card.back:card.front;
        TextView body=text(face,content,content.length()>90?20:content.length()>40?25:30,INK,true,0);
        body.setPadding(dp(10),dp(4),dp(10),dp(16));body.setMinHeight(dp(120));
        if(!answer){
            TextView tap=text(face,"Tap to flip",17,TEAL,true,56);
            tap.setBackground(fill(MINT,17));
        }else{
            text(face,"How well did you remember?",14,MUTED,false,36);
            LinearLayout row=new LinearLayout(this);face.addView(row,-1,-2);
            int[] bg={0xffffe4dd,0xffffedc5,0xffdfeaff,MINT};
            int[] fg={0xff8c3426,0xff764500,0xff214886,TEAL};
            for(int i=0;i<4;i++){
                String grade=GRADES[i];
                int days=Logic.days(card.interval,grade);
                LinearLayout choice=column();choice.setBackground(fill(bg[i],15));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=i==0?0:dp(5);
                row.addView(choice,lp);choice.setPadding(0,dp(12),0,dp(12));
                text(choice,grade,15,fg[i],true,0);
                text(choice,days==0?"10 min":days==1?"1 day":days+" days",12,fg[i],false,0);
                choice.setOnClickListener(v->rate(grade));
            }
        }
    }
    void rate(String grade){
        if(busy)return;
        busy=true;
        if(demo){finish();return;}
        Reviews.grade(this,card,grade);
        List<Card> queue=cards(this);
        if("Later".equals(grade) || queue.isEmpty() || queue.get(0).due>System.currentTimeMillis()
                || !large(this) || !enabled(this) || !getSystemService(KeyguardManager.class).isKeyguardLocked()){
            finish();
            return;
        }
        card=queue.get(0);
        answer=false;
        drawFace();
        scroll.scrollTo(0,0);
        face.setAlpha(0.35f);
        face.setTranslationY(dp(12));
        face.animate().alpha(1f).translationY(0).setDuration(180).withEndAction(()->{
            busy=false;
            face.announceForAccessibility(card.front);
        }).start();
    }
    @Override protected void onResume(){
        super.onResume();
        if(!demo&&!getSystemService(KeyguardManager.class).isKeyguardLocked())finish();
    }
    @Override protected void onStop(){
        super.onStop();
        if(!isChangingConfigurations())finish();
    }
}
