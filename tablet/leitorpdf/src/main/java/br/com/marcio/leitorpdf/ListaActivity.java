package br.com.marcio.leitorpdf;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Tela inicial: lista todos os PDFs do tablet, os abertos por último primeiro. */
public class ListaActivity extends Activity {

    static final String PREFS = "leitor";
    private static final String[] EXT = {".pdf"};

    private final List<File> todos = new ArrayList<>();
    private final List<File> visiveis = new ArrayList<>();
    private Adaptador adaptador;
    private TextView status;
    private EditText filtro;
    private SharedPreferences prefs;
    private boolean buscando;
    private boolean pedindoAcesso;
    private boolean soFavoritos;
    private Button botaoFav;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Color.rgb(32, 33, 36));

        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        topo.setBackgroundColor(Color.rgb(183, 28, 28));
        topo.setPadding(dp(16), dp(10), dp(10), dp(10));

        TextView titulo = new TextView(this);
        titulo.setText("Leitor de PDF");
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
                        ListaActivity.this.abrir(f);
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
            @Override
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

        ListView lista = new ListView(this);
        lista.setDividerHeight(1);
        adaptador = new Adaptador();
        lista.setAdapter(adaptador);
        lista.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                abrir(visiveis.get(pos));
            }
        });
        lista.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                Pastas.alternarFavorito(ListaActivity.this, prefs, visiveis.get(pos));
                filtrar();
                return true;
            }
        });
        raiz.addView(lista, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(raiz);

        status.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (faltaAcessoTotal()) pedirAcessoTotal();
            }
        });

        if (faltaAcessoTotal()) {
            pedirAcessoTotal();
        } else if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
        } else {
            buscar();
        }
    }

    /** Android 11+: para ver PDFs de outras pastas, o app precisa de "acesso a todos os arquivos". */
    private boolean faltaAcessoTotal() {
        return Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager();
    }

    private void pedirAcessoTotal() {
        status.setText("Para achar os PDFs, ligue \"Permitir acesso para gerenciar todos os arquivos\" e volte. (Toque aqui para abrir de novo.)");
        pedindoAcesso = true;
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        buscar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pedindoAcesso && !faltaAcessoTotal()) {
            pedindoAcesso = false;
            buscar();
            return;
        }
        // Reordena: o PDF que acabou de ser lido sobe para o topo
        if (!todos.isEmpty()) {
            ordenar();
            filtrar();
        }
    }

    private void buscar() {
        if (buscando) return;
        buscando = true;
        status.setText("Procurando PDFs no tablet…");
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<File> achados = Busca.procurar(EXT);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        buscando = false;
                        todos.clear();
                        todos.addAll(achados);
                        ordenar();
                        filtrar();
                    }
                });
            }
        }).start();
    }

    private void ordenar() {
        Collections.sort(todos, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                long ua = prefs.getLong("aberto:" + a.getAbsolutePath(), 0);
                long ub = prefs.getLong("aberto:" + b.getAbsolutePath(), 0);
                if (ua != ub) return ua > ub ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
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
            status.setText("Nenhum PDF encontrado. Copie os arquivos para o tablet pelo cabo USB e toque em Atualizar.");
        } else {
            status.setText(visiveis.size() + " de " + todos.size() + " PDFs  ·  toque e segure para favoritar");
        }
    }

    private void abrir(File f) {
        prefs.edit().putLong("aberto:" + f.getAbsolutePath(), System.currentTimeMillis()).apply();
        Intent i = new Intent(this, LeitorActivity.class);
        i.putExtra(LeitorActivity.EXTRA_CAMINHO, f.getAbsolutePath());
        startActivity(i);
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
            TextView nome, info;
            if (v == null) {
                item = new LinearLayout(ListaActivity.this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setPadding(dp(16), dp(12), dp(16), dp(12));
                nome = new TextView(ListaActivity.this);
                nome.setTextColor(Color.WHITE);
                nome.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
                info = new TextView(ListaActivity.this);
                info.setTextColor(Color.GRAY);
                info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                item.addView(nome);
                item.addView(info);
                item.setTag(new TextView[]{nome, info});
            } else {
                item = (LinearLayout) v;
                TextView[] t = (TextView[]) item.getTag();
                nome = t[0];
                info = t[1];
            }
            File f = visiveis.get(pos);
            String n = f.getName();
            nome.setText((Pastas.ehFavorito(prefs, f) ? "★ " : "") + n.substring(0, n.length() - 4));
            String pasta = f.getParentFile() != null ? f.getParentFile().getName() : "";
            int pag = prefs.getInt("pagina:" + f.getAbsolutePath(), -1);
            String lido = pag >= 0 ? "  ·  parou na página " + (pag + 1) : "";
            info.setText(pasta + "  ·  " + Busca.tamanho(f.length()) + lido);
            return item;
        }
    }
}
