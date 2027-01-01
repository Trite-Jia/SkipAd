package local.skip.fixture;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

public class Sample extends Activity {
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout layout=new LinearLayout(this);
        layout.setGravity(Gravity.CENTER);
        layout.setOrientation(LinearLayout.VERTICAL);
        TextView status=new TextView(this);
        status.setText("WAITING");
        Button button=new Button(this);
        button.setText(getIntent().getStringExtra("label"));
        button.setOnClickListener(v -> { status.setText("CLICKED"); button.setEnabled(false); });
        layout.addView(status);
        layout.addView(button, getIntent().getBooleanExtra("wide",false) ? -1 : -2, -2);
        setContentView(layout);
    }
}
