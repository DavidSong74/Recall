package io.recall.voice;

import android.app.*;
import android.content.Context;
import android.os.*;
import static io.recall.voice.Reviews.*;

public class LockSmoke extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Context c=getTargetContext();
        Bundle result=new Bundle();
        Card sample=new Card("What is the capital of Australia?","Canberra");
        sample.due=1;
        try {
            if(!large(c)||!c.getSystemService(KeyguardManager.class).isKeyguardLocked())throw new AssertionError("Lock device and enable centre cards first");
            runOnMainSync(()->{sample.save(c);refresh(c);});
            for(int i=0;i<120;i++){
                SystemClock.sleep(500);
                Card saved=Card.read(sample.id,db(c).getString(sample.id,null));
                if(saved.due!=1){
                    long delay=saved.due-System.currentTimeMillis();
                    if(saved.interval!=1||Math.abs(delay-Logic.DAY)>5000)throw new AssertionError("Expected Hard");
                    if(!c.getSystemService(KeyguardManager.class).isKeyguardLocked())throw new AssertionError("Unlocked");
                    result.putString("result","PASS: locked Hard scheduled in one day");
                    break;
                }
            }
            if(!result.containsKey("result"))throw new AssertionError("Tap to flip and select Hard within one minute");
        }catch(Throwable e){result.putString("error",e.toString());}
        finally{
            runOnMainSync(()->{db(c).edit().remove(sample.id).commit();refresh(c);});
        }
        finish(result.containsKey("error")?0:Activity.RESULT_OK,result);
    }
}
