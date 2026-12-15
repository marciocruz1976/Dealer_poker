package br.com.marcio.videos;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.File;

/**
 * Toca o vídeo em tela cheia. Toque na tela para mostrar os controles.
 * Lembra onde parou e, ao terminar, passa para o próximo vídeo da lista.
 */
public class PlayerActivity extends Activity {

    static final String EXTRA_LISTA = "lista";
    static final String EXTRA_POSICAO = "posicao";

    private VideoView video;
    private MediaController controles;
    private TextView titulo;
    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private String[] lista;
    private int indice;
    private String chave;
    private int retomarEm;

    private final Runnable esconderTitulo = new Runnable() {
        public void run() {
            titulo.setVisibility(View.GONE);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences(ListaActivity.PREFS, MODE_PRIVATE);

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.BLACK);

        video = new VideoView(this);
        raiz.addView(video, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        titulo = new TextView(this);
        titulo.setTextColor(Color.WHITE);
        titulo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        titulo.setBackgroundColor(Color.argb(160, 0, 0, 0));
        titulo.setPadding(dp(16), dp(10), dp(16), dp(10));
        raiz.addView(titulo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        setContentView(raiz);

        controles = new MediaController(this);
        controles.setAnchorView(video);
        video.setMediaController(controles);
        raiz.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mostrarTitulo();
                controles.show(4000);
            }
        });

        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            public void onPrepared(MediaPlayer mp) {
                if (retomarEm > 0) video.seekTo(retomarEm);
                video.start();
                controles.show(2500);
            }
        });
        video.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            public void onCompletion(MediaPlayer mp) {
                // Assistiu até o fim: esquece a posição e vai para o próximo
                if (chave != null) prefs.edit().remove("pos:" + chave).apply();
                chave = null;
                if (lista != null && indice + 1 < lista.length) {
                    abrir(indice + 1, false);
                } else {
                    finish();
                }
            }
        });
        video.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            public boolean onError(MediaPlayer mp, int o, int e) {
                Toast.makeText(PlayerActivity.this,
                        "O tablet não consegue tocar este vídeo (formato não suportado).", Toast.LENGTH_LONG).show();
                chave = null;
                finish();
                return true;
            }
        });

        lista = getIntent().getStringArrayExtra(EXTRA_LISTA);
        if (lista != null && lista.length > 0) {
            int pos = getIntent().getIntExtra(EXTRA_POSICAO, 0);
            if (b != null) {
                pos = b.getInt("indice", pos);
            }
            abrir(Math.max(0, Math.min(lista.length - 1, pos)), true);
        } else if (getIntent().getData() != null) {
            // Aberto por outro app (ex.: gerenciador de arquivos)
            Uri uri = getIntent().getData();
            chave = "file".equals(uri.getScheme()) ? uri.getPath() : uri.toString();
            retomarEm = (int) prefs.getLong("pos:" + chave, 0);
            titulo.setText(uri.getLastPathSegment());
            video.setVideoURI(uri);
            mostrarTitulo();
        } else {
            finish();
        }
    }

    private void abrir(int i, boolean retomar) {
        indice = i;
        File f = new File(lista[i]);
        chave = f.getAbsolutePath();
        retomarEm = retomar ? (int) prefs.getLong("pos:" + chave, 0) : 0;
        String n = f.getName();
        int ponto = n.lastIndexOf('.');
        titulo.setText((ponto > 0 ? n.substring(0, ponto) : n) + "   (" + (i + 1) + " de " + lista.length + ")");
        video.setVideoPath(chave);
        mostrarTitulo();
    }

    private void mostrarTitulo() {
        titulo.setVisibility(View.VISIBLE);
        ui.removeCallbacks(esconderTitulo);
        ui.postDelayed(esconderTitulo, 4000);
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("indice", indice);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (chave != null) {
            int pos = video.getCurrentPosition();
            int dur = video.getDuration();
            // Perto do fim conta como assistido
            if (dur > 0 && pos > dur - 10000) {
                prefs.edit().remove("pos:" + chave).apply();
            } else if (pos > 0) {
                prefs.edit().putLong("pos:" + chave, pos).apply();
            }
            retomarEm = pos;
        }
        video.pause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LOW_PROFILE);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(esconderTitulo);
        video.stopPlayback();
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
