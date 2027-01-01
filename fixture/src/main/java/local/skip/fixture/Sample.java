package local.skip.fixture;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.hardware.*;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

public class Sample extends Activity implements SensorEventListener {
    private SensorManager sensors;
    private TextView status;
    private boolean launched;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout layout=new LinearLayout(this);
        layout.setGravity(Gravity.CENTER);
        layout.setOrientation(LinearLayout.VERTICAL);
        status=new TextView(this);
        status.setText("WAITING");
        Button button=new Button(this);
        button.setText(getIntent().getStringExtra("label"));
        button.setOnClickListener(v -> { status.setText("CLICKED"); button.setEnabled(false); });
        layout.addView(status);
        layout.addView(button, getIntent().getBooleanExtra("wide",false) ? -1 : -2, -2);
        setContentView(layout);
        if ("local.skip.shop".equals(getPackageName())) {
            status.setText("DESTINATION");
            return;
        }
        String mode=getIntent().getStringExtra("mode");
        if ("popup".equals(mode)) {
            layout.removeView(button);
            layout.postDelayed(()->{
                if (!isFinishing() && !isDestroyed()) new AlertDialog.Builder(this)
                    .setTitle("测试窗口").setMessage("本地样例")
                    .setNegativeButton(getIntent().getStringExtra("label"),(d,i)->status.setText("DISMISSED"))
                    .show();
            },600);
        } else if ("motion".equals(mode)) {
            layout.removeView(button);
            status.setText(getIntent().getStringExtra("label"));
            sensors=getSystemService(SensorManager.class);
            sensors.registerListener(this,sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
                    SensorManager.SENSOR_DELAY_GAME);
        }
    }
    @Override public void onSensorChanged(SensorEvent event) {
        if (launched || Math.abs(event.values[0])<15) return;
        launched=true;
        sensors.unregisterListener(this);
        status.setText("RETURNED");
        startActivity(new Intent().setClassName("local.skip.shop",Sample.class.getName()));
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy) {}
    @Override protected void onPause() {
        if (sensors!=null) sensors.unregisterListener(this);
        super.onPause();
    }
}
