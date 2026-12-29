package io.recall.voice;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.RecognizerIntent;
import android.service.notification.StatusBarNotification;
import java.util.*;
import static io.recall.voice.Reviews.*;

public class Smoke extends Instrumentation {
    public void onCreate(Bundle args){super.onCreate(args);start();}
    void check(boolean condition){if(!condition)throw new AssertionError();}
    Notification current(){
        for(StatusBarNotification item:getTargetContext().getSystemService(NotificationManager.class).getActiveNotifications())
            if(item.getId()==ID)return item.getNotification();
        throw new AssertionError("Missing notification");
    }
    public void onStart(){
        Bundle result=new Bundle();
        try {
            Context c=getTargetContext();
            check(cards(c).isEmpty());
            check(Arrays.equals(Logic.parse("Front: red. Back: rouge"),new String[]{"red.","rouge"}));
            check(Logic.parse("Question only")[1].isEmpty());
            check(Logic.days(2,"Good")==5 && Logic.days(5,"Again")==0 && Logic.days(100,"Easy")==365);
            Main a=(Main)startActivitySync(new Intent(c,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()->{
                Intent speech=new Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS,
                    new ArrayList<>(Collections.singletonList("Question, what is the capital of Australia? Answer, Canberra")));
                a.onActivityResult(8,Activity.RESULT_OK,speech);
                check(a.front.getText().toString().equals("what is the capital of Australia?"));
                check(a.back.getText().toString().equals("Canberra"));
                a.save();
                a.finish();
            });
            check(cards(c).size()==1);
            long end=System.currentTimeMillis()+120000;
            while(c.getSystemService(NotificationManager.class).getActiveNotifications().length==0 && System.currentTimeMillis()<end)SystemClock.sleep(500);
            Notification question=current();
            check(question.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Australia"));
            question.actions[0].actionIntent.send();
            SystemClock.sleep(1500);
            Notification answer=current();
            check("Canberra".contentEquals(answer.extras.getCharSequence(Notification.EXTRA_TEXT)));
            answer.actions[1].actionIntent.send();
            SystemClock.sleep(1500);
            Card card=cards(c).get(0);
            check(card.interval==2 && card.due>System.currentTimeMillis()+Logic.DAY);
            check(c.getSystemService(NotificationManager.class).getActiveNotifications().length==0);
            result.putString("result","PASS: transcript, save, alarm, reveal, Good, reschedule");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("error",android.util.Log.getStackTraceString(e));finish(0,result);}
    }
}
