package io.recall.voice;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import static io.recall.voice.Reviews.*;

public class QueueSmoke extends Instrumentation {
    public void onCreate(Bundle args){super.onCreate(args);start();}
    void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public void onStart(){
        Context c=getTargetContext();
        Bundle result=new Bundle();
        try{
            require(cards(c).isEmpty(),"Use an empty test installation");
            require(c.getSystemService(KeyguardManager.class).isKeyguardLocked(),"Lock emulator");
            c.getSharedPreferences("prefs",0).edit().putBoolean("large",true).commit();
            require(large(c)&&enabled(c),"Grant overlay and notification permissions");
            Card[] samples=new Card[5];
            for(int i=0;i<5;i++){
                samples[i]=new Card("Question "+i,"Answer "+i);
                samples[i].due=i==4?System.currentTimeMillis()+Logic.DAY:i+1;
                samples[i].save(c);
            }
            LockCard a=(LockCard)startActivitySync(new Intent(c,LockCard.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SystemClock.sleep(1200);
            for(int i=0;i<4;i++){
                final int index=i;
                runOnMainSync(()->{
                    require(!a.isFinishing()&&!a.answer&&a.card.id.equals(samples[index].id),"Unexpected front "+index);
                    a.face.performClick();
                });
                SystemClock.sleep(800);
                runOnMainSync(()->{
                    require(a.answer,"Flip failed");
                    LinearLayout ratings=(LinearLayout)a.face.getChildAt(a.face.getChildCount()-1);
                    ratings.getChildAt(index).performClick();
                });
                SystemClock.sleep(700);
                require(c.getSystemService(KeyguardManager.class).isKeyguardLocked(),"Unlocked");
                Card saved=Card.read(samples[i].id,db(c).getString(samples[i].id,null));
                require(saved.interval==Logic.days(0,GRADES[i])&&saved.due>System.currentTimeMillis(),"Rating failed");
            }
            require(a.isFinishing()||a.isDestroyed(),"Did not close after last due card");
            require(cards(c).get(0).due>System.currentTimeMillis(),"Due card left");
            result.putString("result","PASS: four grades, three automatic transitions, future card excluded, still locked");
        }catch(Throwable t){result.putString("error",android.util.Log.getStackTraceString(t));}
        finish(result.containsKey("error")?0:Activity.RESULT_OK,result);
    }
}
