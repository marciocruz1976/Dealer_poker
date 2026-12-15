package br.com.marcio.leitorpdf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.shockwave.pdfium.PdfDocument;
import com.shockwave.pdfium.PdfiumCore;
import com.shockwave.pdfium.util.Size;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Mostra o PDF com as páginas uma embaixo da outra.
 * Arraste para cima/baixo para folhear, faça pinça (dois dedos) ou use − e + para o zoom.
 */
public class LeitorActivity extends Activity {

    static final String EXTRA_CAMINHO = "caminho";
    private static final float ZOOM_MIN = 1f, ZOOM_MAX = 3f;

    private PdfiumCore core;
    private PdfDocument doc;
    private ParcelFileDescriptor descritor;
    private int[] largPt, altPt;
    private final Set<Integer> abertas = new HashSet<>();

    // O pdfium não aceita duas páginas desenhando ao mesmo tempo: uma fila só
    private final ExecutorService fila = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LruCache<Integer, Bitmap> cache;

    private ListView lista;
    private HorizontalScrollView rolagemLateral;
    private TextView indicador;
    private Adaptador adaptador;
    private ScaleGestureDetector pinca;

    private volatile float zoom = 1f;
    private boolean gestoPinca;
    private float zoomPinca = 1f;
    private int larguraTela;
    private volatile int primeiraVisivel, ultimaVisivel;
    private volatile boolean fechando;
    private String chave;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences(ListaActivity.PREFS, MODE_PRIVATE);

        int memoria = (int) (Runtime.getRuntime().maxMemory() / 1024);
        cache = new LruCache<Integer, Bitmap>(memoria / 3) {
            @Override
            protected int sizeOf(Integer k, Bitmap v) {
                return v.getByteCount() / 1024;
            }
        };

        if (!abrirDocumento()) {
            finish();
            return;
        }
        zoom = prefs.getFloat("zoom:" + chave, 1f);
        montarTela();

        int pagina = prefs.getInt("pagina:" + chave, 0);
        if (pagina > 0 && pagina < largPt.length) lista.setSelection(pagina);
    }

    private boolean abrirDocumento() {
        try {
            String caminho = getIntent().getStringExtra(EXTRA_CAMINHO);
            Uri uri = getIntent().getData();
            if (caminho != null) {
                chave = caminho;
                descritor = ParcelFileDescriptor.open(new File(caminho), ParcelFileDescriptor.MODE_READ_ONLY);
            } else if (uri != null) {
                if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
                    chave = uri.getPath();
                    descritor = ParcelFileDescriptor.open(new File(chave), ParcelFileDescriptor.MODE_READ_ONLY);
                } else {
                    chave = uri.toString();
                    descritor = getContentResolver().openFileDescriptor(uri, "r");
                }
            }
            if (descritor == null) throw new IllegalStateException("sem arquivo");
            core = new PdfiumCore(this);
            doc = core.newDocument(descritor);
            int n = core.getPageCount(doc);
            if (n <= 0) throw new IllegalStateException("PDF vazio");
            largPt = new int[n];
            altPt = new int[n];
            for (int i = 0; i < n; i++) {
                Size s = core.getPageSize(doc, i);
                largPt[i] = Math.max(1, s.getWidth());
                altPt[i] = Math.max(1, s.getHeight());
            }
            return true;
        } catch (com.shockwave.pdfium.PdfPasswordException e) {
            Toast.makeText(this, "Este PDF tem senha e não pode ser aberto.", Toast.LENGTH_LONG).show();
        } catch (Throwable e) {
            Toast.makeText(this, "Não consegui abrir este PDF.", Toast.LENGTH_LONG).show();
        }
        return false;
    }

    private void montarTela() {
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.rgb(64, 64, 64));

        larguraTela = getResources().getDisplayMetrics().widthPixels;

        rolagemLateral = new HorizontalScrollView(this);
        rolagemLateral.setFillViewport(true);
        rolagemLateral.setHorizontalScrollBarEnabled(true);

        lista = new ListView(this);
        lista.setDivider(null);
        lista.setDividerHeight(dp(8));
        lista.setBackgroundColor(Color.rgb(64, 64, 64));
        lista.setCacheColorHint(Color.TRANSPARENT);
        adaptador = new Adaptador();
        lista.setAdapter(adaptador);
        lista.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int estado) {}

            public void onScroll(AbsListView v, int primeira, int quantas, int total) {
                primeiraVisivel = primeira;
                ultimaVisivel = primeira + Math.max(quantas, 1) - 1;
                atualizarIndicador();
            }
        });
        rolagemLateral.addView(lista, new FrameLayout.LayoutParams(larguraLista(), ViewGroup.LayoutParams.MATCH_PARENT));
        raiz.addView(rolagemLateral, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Barra de baixo: − [página] +
        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setBackgroundColor(Color.argb(200, 0, 0, 0));
        barra.setPadding(dp(6), dp(2), dp(6), dp(2));

        Button menos = botao("−");
        menos.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mudarZoom(zoom / 1.25f);
            }
        });
        indicador = new TextView(this);
        indicador.setTextColor(Color.WHITE);
        indicador.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        indicador.setPadding(dp(16), dp(8), dp(16), dp(8));
        indicador.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                irParaPagina();
            }
        });
        Button mais = botao("+");
        mais.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mudarZoom(zoom * 1.25f);
            }
        });
        barra.addView(menos);
        barra.addView(indicador);
        barra.addView(mais);

        FrameLayout.LayoutParams lpBarra = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lpBarra.bottomMargin = dp(12);
        raiz.addView(barra, lpBarra);

        setContentView(raiz);

        pinca = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector d) {
                zoomPinca = 1f;
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector d) {
                zoomPinca *= d.getScaleFactor();
                float previa = Math.max(ZOOM_MIN / zoom, Math.min(ZOOM_MAX / zoom, zoomPinca));
                rolagemLateral.setScaleX(previa);
                rolagemLateral.setScaleY(previa);
                return true;
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector d) {
                rolagemLateral.setScaleX(1f);
                rolagemLateral.setScaleY(1f);
                mudarZoom(zoom * zoomPinca);
            }
        });
        atualizarIndicador();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (pinca == null) return super.dispatchTouchEvent(ev);
        pinca.onTouchEvent(ev);
        int acao = ev.getActionMasked();
        if (acao == MotionEvent.ACTION_DOWN) gestoPinca = false;
        if (!gestoPinca && (pinca.isInProgress() || ev.getPointerCount() > 1)) {
            // Começou a pinça: cancela a rolagem da lista até soltar os dedos
            gestoPinca = true;
            MotionEvent cancelar = MotionEvent.obtain(ev);
            cancelar.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancelar);
            cancelar.recycle();
        }
        if (gestoPinca) {
            if (acao == MotionEvent.ACTION_UP || acao == MotionEvent.ACTION_CANCEL) gestoPinca = false;
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    private Button botao(String t) {
        Button bt = new Button(this);
        bt.setText(t);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        bt.setMinWidth(dp(56));
        return bt;
    }

    private int larguraLista() {
        return Math.round(larguraTela * zoom);
    }

    private void mudarZoom(float novo) {
        novo = Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, novo));
        if (Math.abs(novo - zoom) < 0.02f) return;
        int pagina = lista.getFirstVisiblePosition();
        View primeira = lista.getChildAt(0);
        float fracao = 0;
        if (primeira != null && primeira.getHeight() > 0) fracao = -primeira.getTop() / (float) primeira.getHeight();
        float centroX = (rolagemLateral.getScrollX() + rolagemLateral.getWidth() / 2f) / larguraLista();

        zoom = novo;
        cache.evictAll();
        ViewGroup.LayoutParams lp = lista.getLayoutParams();
        lp.width = larguraLista();
        lista.setLayoutParams(lp);
        adaptador.notifyDataSetChanged();

        int altura = alturaPagina(pagina);
        lista.setSelectionFromTop(pagina, -Math.round(fracao * altura));
        final int alvoX = Math.round(centroX * larguraLista() - rolagemLateral.getWidth() / 2f);
        rolagemLateral.post(new Runnable() {
            public void run() {
                rolagemLateral.scrollTo(Math.max(0, alvoX), 0);
            }
        });
        prefs.edit().putFloat("zoom:" + chave, zoom).apply();
    }

    private int alturaPagina(int i) {
        return Math.round(larguraLista() * (altPt[i] / (float) largPt[i]));
    }

    private void atualizarIndicador() {
        if (indicador == null || largPt == null) return;
        int atual = Math.min(largPt.length, Math.max(1, primeiraVisivel + 1));
        if (lista != null && lista.getLastVisiblePosition() == largPt.length - 1 && !lista.canScrollVertically(1)) {
            atual = largPt.length;
        }
        indicador.setText(atual + " / " + largPt.length);
    }

    private void irParaPagina() {
        final EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_NUMBER);
        campo.setHint("1 a " + largPt.length);
        new AlertDialog.Builder(this)
                .setTitle("Ir para a página")
                .setView(campo)
                .setPositiveButton("Ir", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            int p = Integer.parseInt(campo.getText().toString().trim()) - 1;
                            p = Math.max(0, Math.min(largPt.length - 1, p));
                            lista.setSelection(p);
                        } catch (NumberFormatException ignorado) {
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void desenhar(final int pagina, final int largura, final int altura) {
        fila.execute(new Runnable() {
            public void run() {
                // Se a página já saiu da tela ou o zoom mudou, nem desenha
                if (fechando || pagina < primeiraVisivel - 1 || pagina > ultimaVisivel + 1) return;
                if (largura != larguraLista()) return;
                if (cache.get(pagina) != null) return;
                Bitmap bmp;
                try {
                    if (!abertas.contains(pagina)) {
                        core.openPage(doc, pagina);
                        abertas.add(pagina);
                    }
                    bmp = Bitmap.createBitmap(largura, altura, Bitmap.Config.RGB_565);
                    bmp.eraseColor(Color.WHITE);
                    core.renderPageBitmap(doc, bmp, pagina, 0, 0, largura, altura);
                } catch (OutOfMemoryError e) {
                    cache.evictAll();
                    return;
                } catch (Throwable e) {
                    return;
                }
                final Bitmap pronto = bmp;
                ui.post(new Runnable() {
                    public void run() {
                        if (fechando || largura != larguraLista()) return;
                        cache.put(pagina, pronto);
                        for (int i = 0; i < lista.getChildCount(); i++) {
                            View v = lista.getChildAt(i);
                            Object tag = v.getTag();
                            if (tag instanceof Integer && (Integer) tag == pagina) {
                                ((ImageView) v).setImageBitmap(pronto);
                            }
                        }
                    }
                });
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (lista != null && chave != null) {
            prefs.edit().putInt("pagina:" + chave, lista.getFirstVisiblePosition()).apply();
        }
    }

    @Override
    protected void onDestroy() {
        fechando = true;
        fila.execute(new Runnable() {
            public void run() {
                try {
                    if (core != null && doc != null) core.closeDocument(doc);
                    if (descritor != null) descritor.close();
                } catch (Throwable ignorado) {
                }
            }
        });
        fila.shutdown();
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private class Adaptador extends BaseAdapter {
        public int getCount() {
            return largPt.length;
        }

        public Object getItem(int p) {
            return p;
        }

        public long getItemId(int p) {
            return p;
        }

        public View getView(int pos, View v, ViewGroup pai) {
            ImageView img = v instanceof ImageView ? (ImageView) v : new ImageView(LeitorActivity.this);
            img.setScaleType(ImageView.ScaleType.FIT_XY);
            img.setBackgroundColor(Color.WHITE);
            int largura = larguraLista();
            int altura = alturaPagina(pos);
            img.setLayoutParams(new AbsListView.LayoutParams(largura, altura));
            img.setTag(pos);
            Bitmap bmp = cache.get(pos);
            img.setImageBitmap(bmp);
            if (bmp == null) {
                // Garante que a página pedida conte como visível na hora de desenhar
                if (pos < primeiraVisivel - 1 || pos > ultimaVisivel + 1) {
                    primeiraVisivel = Math.min(primeiraVisivel, pos);
                    ultimaVisivel = Math.max(ultimaVisivel, pos);
                }
                desenhar(pos, largura, altura);
            }
            return img;
        }
    }
}
