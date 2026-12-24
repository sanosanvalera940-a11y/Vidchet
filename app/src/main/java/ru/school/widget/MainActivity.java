package ru.school.widget;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(32, 32, 32, 32);

        Button save = new Button(this);
        save.setText("Сохранить");

        EditText edit = new EditText(this);
        edit.setGravity(Gravity.TOP);
        edit.setText(ScheduleWidget.load(this));

        save.setOnClickListener(v -> {
            getSharedPreferences("data", MODE_PRIVATE).edit()
                    .putString("text", edit.getText().toString()).apply();
            ScheduleWidget.updateAll(this);
            Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
        });

        box.addView(save);
        box.addView(edit, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(box);
    }
}
