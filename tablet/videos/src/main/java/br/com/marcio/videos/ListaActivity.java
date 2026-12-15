package br.com.marcio.videos;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.ThumbnailUtils;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Tela inicial: grade com todos os vídeos do tablet e a miniatura de cada um. */
public class ListaActivity extends Activity {

    static final String PREFS = "videos";
    private static final String[] EXT = {".mp4", ".m4v", ".3gp", ".webm", ".mkv", ".ts", ".mov", ".avi"};

    private final List<File> todos = new ArrayList<>();
    private final List<File> visiveis = new ArrayList<>();
    private Adaptador adaptador;
    private TextView status;
    private EditText filtro;
    private SharedPreferences prefs;
    private boolean buscando;
    private boolean soFavoritos;
    private Button botaoFav;

    private final ExecutorService miniaturas = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LruCache<String, Bitmap> cache;
    private GridView grade;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        cache = new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 1024 / 6)) {
            @Override
            protected int sizeOf(String k, Bitmap v) {
                return v.getByteCount() / 1024;
            }
        };

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Color.rgb(18, 18, 18));

        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        topo.setBackgroundColor(Color.rgb(21, 101, 192));
        topo.setPadding(dp(16), dp(10), dp(10), dp(10));

        TextView titulo = new TextView(this);
        titulo.setText("Vídeos");
        titulo.setTextColor(Color.WHITE);
        titulo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        topo.addView(titulo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button pastas = new Button(this);
        pastas.setText("Pastas");
        pastas.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Pastas.navegar(ListaActivity.this, prefs, EXT, new Pastas.AoEscolher() {
                    public void abrir(File f) {
                        tocarArquivo(f);
                    }

                    public void favoritosMudaram() {
                        filtrar();
                    }
                });
            }
        });
        topo.addView(pastas);

        botaoFav = new Button(this);
        botaoFav.setText("☆ Favoritos");
        botaoFav.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                soFavoritos = !soFavoritos;
                botaoFav.setText(soFavoritos ? "★ Favoritos" : "☆ Favoritos");
                filtrar();
            }
        });
        topo.addView(botaoFav);

        Button atualizar = new Button(this);
        atualizar.setText("Atualizar");
        atualizar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                buscar();
            }
        });
        topo.addView(atualizar);
        raiz.addView(topo);

        filtro = new EditText(this);
        filtro.setHint("Procurar pelo nome…");
        filtro.setSingleLine(true);
        filtro.setTextColor(Color.WHITE);
        filtro.setHintTextColor(Color.GRAY);
        filtro.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) {
                filtrar();
            }
        });
        LinearLayout.LayoutParams lpFiltro = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpFiltro.setMargins(dp(12), dp(6), dp(12), 0);
        raiz.addView(filtro, lpFiltro);

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        status.setPadding(dp(16), dp(6), dp(16), dp(6));
        raiz.addView(status);

        grade = new GridView(this);
        grade.setNumColumns(GridView.AUTO_FIT);
        grade.setColumnWidth(dp(220));
        grade.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grade.setHorizontalSpacing(dp(10));
        grade.setVerticalSpacing(dp(14));
        grade.setPadding(dp(10), dp(4), dp(10), dp(10));
        grade.setClipToPadding(false);
        adaptador = new Adaptador();
        grade.setAdapter(adaptador);
        grade.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                tocar(pos);
            }
        });
        grade.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                Pastas.alternarFavorito(ListaActivity.this, prefs, visiveis.get(pos));
                filtrar();
                return true;
            }
        });
        raiz.addView(grade, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(raiz);

        String permissao = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(permissao) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{permissao}, 1);
        } else {
            buscar();
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        buscar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Atualiza o "continuar de onde parou" depois de assistir
        if (adaptador != null) adaptador.notifyDataSetChanged();
    }

    @Override
    protected void onDestroy() {
        miniaturas.shutdownNow();
        super.onDestroy();
    }

    private void buscar() {
        if (buscando) return;
        buscando = true;
        status.setText("Procurando vídeos no tablet…");
        new Thread(new Runnable() {
            public void run() {
                final List<File> achados = Busca.procurar(EXT);
                Collections.sort(achados, new Comparator<File>() {
                    public int compare(File a, File b) {
                        String pa = a.getParent() == null ? "" : a.getParent();
                        String pb = b.getParent() == null ? "" : b.getParent();
                        int c = pa.compareToIgnoreCase(pb);
                        return c != 0 ? c : a.getName().compareToIgnoreCase(b.getName());
                    }
                });
                ui.post(new Runnable() {
                    public void run() {
                        buscando = false;
                        todos.clear();
                        todos.addAll(achados);
                        filtrar();
                    }
                });
            }
        }).start();
    }

    private void filtrar() {
        String f = filtro.getText().toString().trim().toLowerCase(Locale.ROOT);
        visiveis.clear();
        List<File> origem = soFavoritos ? Pastas.listaFavoritos(prefs) : todos;
        for (File a : origem) {
            if (f.isEmpty() || a.getName().toLowerCase(Locale.ROOT).contains(f)) visiveis.add(a);
        }
        adaptador.notifyDataSetChanged();
        if (soFavoritos) {
            status.setText(origem.isEmpty()
                    ? "Nenhum favorito ainda. Toque e segure num arquivo para favoritar."
                    : visiveis.size() + " favoritos  ·  toque e segure para tirar dos favoritos");
            return;
        }
        if (buscando) return;
        if (todos.isEmpty()) {
            status.setText("Nenhum vídeo encontrado. Copie os vídeos para o tablet pelo cabo USB e toque em Atualizar.");
        } else {
            status.setText(visiveis.size() + " de " + todos.size() + " vídeos  ·  toque e segure para favoritar");
        }
    }

    private void tocar(int pos) {
        String[] caminhos = new String[visiveis.size()];
        for (int i = 0; i < caminhos.length; i++) caminhos[i] = visiveis.get(i).getAbsolutePath();
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra(PlayerActivity.EXTRA_LISTA, caminhos);
        i.putExtra(PlayerActivity.EXTRA_POSICAO, pos);
        startActivity(i);
    }

    private void tocarArquivo(File f) {
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra(PlayerActivity.EXTRA_LISTA, new String[]{f.getAbsolutePath()});
        i.putExtra(PlayerActivity.EXTRA_POSICAO, 0);
        startActivity(i);
    }

    static String tempo(long ms) {
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, seg = s % 60;
        return h > 0 ? String.format(Locale.US, "%d:%02d:%02d", h, m, seg) : String.format(Locale.US, "%d:%02d", m, seg);
    }

    /** Miniatura: memória → arquivo guardado → gera a partir do vídeo (lento, só na primeira vez). */
    private void carregarMiniatura(final File video, final ImageView destino) {
        final String chave = video.getAbsolutePath() + "|" + video.lastModified();
        destino.setTag(chave);
        Bitmap b = cache.get(chave);
        destino.setImageBitmap(b);
        if (b != null) return;
        miniaturas.execute(new Runnable() {
            public void run() {
                if (!chave.equals(destino.getTag())) return;
                File guardada = new File(getCacheDir(), "mini_" + Integer.toHexString(chave.hashCode()) + ".jpg");
                Bitmap bmp = null;
                try {
                    if (guardada.exists()) bmp = BitmapFactory.decodeFile(guardada.getPath());
                    if (bmp == null) {
                        bmp = ThumbnailUtils.createVideoThumbnail(video.getPath(), MediaStore.Images.Thumbnails.MINI_KIND);
                        if (bmp != null) {
                            FileOutputStream saida = new FileOutputStream(guardada);
                            bmp.compress(Bitmap.CompressFormat.JPEG, 80, saida);
                            saida.close();
                        }
                    }
                } catch (Throwable ignorado) {
                }
                if (bmp == null) return;
                final Bitmap pronta = bmp;
                ui.post(new Runnable() {
                    public void run() {
                        cache.put(chave, pronta);
                        if (chave.equals(destino.getTag())) destino.setImageBitmap(pronta);
                    }
                });
            }
        });
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private class Adaptador extends BaseAdapter {
        public int getCount() {
            return visiveis.size();
        }

        public Object getItem(int p) {
            return visiveis.get(p);
        }

        public long getItemId(int p) {
            return p;
        }

        public View getView(int pos, View v, ViewGroup pai) {
            LinearLayout item;
            ImageView mini;
            TextView nome, info, continuar;
            if (v == null) {
                item = new LinearLayout(ListaActivity.this);
                item.setOrientation(LinearLayout.VERTICAL);

                FrameLayout quadro = new FrameLayout(ListaActivity.this);
                quadro.setBackgroundColor(Color.rgb(45, 45, 45));
                mini = new ImageView(ListaActivity.this);
                mini.setScaleType(ImageView.ScaleType.CENTER_CROP);
                quadro.addView(mini, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                continuar = new TextView(ListaActivity.this);
                continuar.setTextColor(Color.WHITE);
                continuar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                continuar.setBackgroundColor(Color.argb(190, 21, 101, 192));
                continuar.setPadding(dp(6), dp(2), dp(6), dp(2));
                quadro.addView(continuar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.RIGHT));
                item.addView(quadro, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(124)));

                nome = new TextView(ListaActivity.this);
                nome.setTextColor(Color.WHITE);
                nome.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                nome.setMaxLines(2);
                nome.setEllipsize(TextUtils.TruncateAt.END);
                nome.setPadding(0, dp(4), 0, 0);
                info = new TextView(ListaActivity.this);
                info.setTextColor(Color.GRAY);
                info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                info.setSingleLine(true);
                info.setEllipsize(TextUtils.TruncateAt.END);
                item.addView(nome);
                item.addView(info);
                item.setTag(new View[]{mini, nome, info, continuar});
            } else {
                item = (LinearLayout) v;
                View[] t = (View[]) item.getTag();
                mini = (ImageView) t[0];
                nome = (TextView) t[1];
                info = (TextView) t[2];
                continuar = (TextView) t[3];
            }
            File f = visiveis.get(pos);
            String n = f.getName();
            int ponto = n.lastIndexOf('.');
            nome.setText((Pastas.ehFavorito(prefs, f) ? "★ " : "") + (ponto > 0 ? n.substring(0, ponto) : n));
            String pasta = f.getParentFile() != null ? f.getParentFile().getName() : "";
            info.setText(pasta + "  ·  " + Busca.tamanho(f.length()));
            long parou = prefs.getLong("pos:" + f.getAbsolutePath(), 0);
            if (parou > 5000) {
                continuar.setText("▶ " + tempo(parou));
                continuar.setVisibility(View.VISIBLE);
            } else {
                continuar.setVisibility(View.GONE);
            }
            carregarMiniatura(f, mini);
            return item;
        }
    }
}
