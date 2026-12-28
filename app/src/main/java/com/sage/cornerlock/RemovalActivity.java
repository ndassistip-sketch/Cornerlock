package com.sage.cornerlock;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.Date;

/** Shown when someone tries to uninstall: possible only 08:00 to 09:00, with that day's code. */
public class RemovalActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(24 * d);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(24, 20, 16));
        root.setPadding(pad, pad, pad, pad);

        TextView msg = new TextView(this);
        msg.setTextColor(Color.rgb(236, 226, 205));
        msg.setTextSize(18);
        msg.setGravity(Gravity.CENTER);
        root.addView(msg);

        if (!Removal.inWindow()) {
            msg.setText("Corner Lock si pu\u00f2 togliere solo tra le " + Removal.FROM_HOUR + ":00 e le "
                    + Removal.TO_HOUR + ":00, con il codice del giorno che l'app mostra in quell'ora.");
            Button ok = new Button(this);
            ok.setText("Chiudi");
            ok.setOnClickListener(v -> finish());
            root.addView(ok);
        } else {
            msg.setText("Scrivi il codice di oggi. Lo trovi nella schermata principale di Corner Lock.\n\n"
                    + "La prima volta registra solo la richiesta: si pu\u00f2 togliere il giorno dopo, nella stessa ora.");
            EditText code = new EditText(this);
            code.setInputType(InputType.TYPE_CLASS_NUMBER);
            code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
            code.setGravity(Gravity.CENTER);
            code.setTextColor(Color.WHITE);
            root.addView(code, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            Button go = new Button(this);
            go.setText("Conferma");
            go.setOnClickListener(v -> {
                Removal.Result r = Removal.confirm(this, code.getText().toString());
                switch (r) {
                    case OK:
                        String until = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(Removal.okUntil(this)));
                        Toast.makeText(this, "Hai tempo fino alle " + until + ". Riprova ora.", Toast.LENGTH_LONG).show();
                        finish();
                        break;
                    case REQUESTED:
                        Toast.makeText(this, "Richiesta registrata. Si pu\u00f2 togliere domani, tra le " + Removal.FROM_HOUR
                                + ":00 e le " + Removal.TO_HOUR + ":00, con il codice di domani.", Toast.LENGTH_LONG).show();
                        finish();
                        break;
                    case ALREADY_REQUESTED:
                        Toast.makeText(this, "Gi\u00e0 richiesto oggi. Torna domani.", Toast.LENGTH_LONG).show();
                        finish();
                        break;
                    default:
                        Toast.makeText(this, "Codice sbagliato.", Toast.LENGTH_LONG).show();
                }
            });
            root.addView(go);
        }
        setContentView(root);
    }
}
