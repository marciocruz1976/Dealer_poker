package br.com.marcio.leitorpdf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Environment;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Favoritos (guardados no próprio app) e um navegador de pastas simples:
 * toque numa pasta para entrar, num arquivo para abrir; toque e segure num arquivo para favoritar.
 */
final class Pastas {
    interface AoEscolher {
        void abrir(File arquivo);

        void favoritosMudaram();
    }

    private Pastas() {}

    // ---------- Favoritos ----------

    static Set<String> favoritos(SharedPreferences p) {
        return new HashSet<>(p.getStringSet("favoritos", new HashSet<String>()));
    }

    static boolean ehFavorito(SharedPreferences p, File f) {
        return p.getStringSet("favoritos", new HashSet<String>()).contains(f.getAbsolutePath());
    }

    /** Liga/desliga o favorito e devolve true se agora é favorito. */
    static boolean alternarFavorito(Activity a, SharedPreferences p, File f) {
        Set<String> fav = favoritos(p);
        boolean agora;
        if (fav.remove(f.getAbsolutePath())) {
            agora = false;
        } else {
            fav.add(f.getAbsolutePath());
            agora = true;
        }
        p.edit().putStringSet("favoritos", fav).apply();
        Toast.makeText(a, (agora ? "★ Adicionado aos favoritos: " : "Removido dos favoritos: ") + f.getName(),
                Toast.LENGTH_SHORT).show();
        return agora;
    }

    /** Favoritos que ainda existem no aparelho, em ordem de nome. */
    static List<File> listaFavoritos(SharedPreferences p) {
        List<File> lista = new ArrayList<>();
        for (String c : favoritos(p)) {
            File f = new File(c);
            if (f.isFile()) lista.add(f);
        }
        java.util.Collections.sort(lista, new Comparator<File>() {
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return lista;
    }

    // ---------- Navegador de pastas ----------

    static void navegar(final Activity a, final SharedPreferences p, final String[] ext, final AoEscolher cb) {
        String ultima = p.getString("ultima_pasta", null);
        File inicio = ultima != null && new File(ultima).isDirectory() ? new File(ultima) : null;
        mostrar(a, p, ext, cb, inicio);
    }

    /** pasta == null mostra a lista de lugares (memória interna, cartão SD). */
    private static void mostrar(final Activity a, final SharedPreferences p, final String[] ext,
                                final AoEscolher cb, final File pasta) {
        final List<File> itens = new ArrayList<>();
        final List<String> rotulos = new ArrayList<>();

        if (pasta == null) {
            Set<String> vistos = new HashSet<>();
            File interna = Environment.getExternalStorageDirectory();
            for (File r : Busca.raizes()) {
                if (r == null || !r.isDirectory() || !r.canRead()) continue;
                String[] dentro = r.list();
                if (dentro == null || dentro.length == 0) continue;
                String chave;
                try {
                    chave = r.getCanonicalPath();
                } catch (Exception e) {
                    chave = r.getAbsolutePath();
                }
                if (!vistos.add(chave) || r.getName().equals("emulated") || r.getName().equals("self")) continue;
                itens.add(r);
                rotulos.add(r.getAbsolutePath().equals(interna.getAbsolutePath())
                        ? "📱  Memória interna" : "💾  " + r.getAbsolutePath());
            }
        } else {
            p.edit().putString("ultima_pasta", pasta.getAbsolutePath()).apply();
            itens.add(null);
            rotulos.add("⬆  Voltar");
            File[] dentro = pasta.listFiles();
            if (dentro == null) dentro = new File[0];
            Arrays.sort(dentro, new Comparator<File>() {
                public int compare(File x, File y) {
                    if (x.isDirectory() != y.isDirectory()) return x.isDirectory() ? -1 : 1;
                    return x.getName().compareToIgnoreCase(y.getName());
                }
            });
            for (File f : dentro) {
                if (f.getName().startsWith(".")) continue;
                if (f.isDirectory()) {
                    itens.add(f);
                    rotulos.add("📁  " + f.getName());
                } else if (combina(f, ext)) {
                    itens.add(f);
                    rotulos.add((ehFavorito(p, f) ? "★  " : "📄  ") + f.getName());
                }
            }
            if (itens.size() == 1) rotulos.set(0, "⬆  Voltar   (nada aqui)");
        }

        final AlertDialog dialogo = new AlertDialog.Builder(a)
                .setTitle(pasta == null ? "Escolha onde procurar" : pasta.getAbsolutePath())
                .setItems(rotulos.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        File f = itens.get(i);
                        if (f == null) {
                            File pai = pasta.getParentFile();
                            boolean ehRaiz = false;
                            for (File r : Busca.raizes()) {
                                if (r != null && r.getAbsolutePath().equals(pasta.getAbsolutePath())) ehRaiz = true;
                            }
                            mostrar(a, p, ext, cb, ehRaiz || pai == null || !pai.canRead() ? null : pai);
                        } else if (f.isDirectory()) {
                            mostrar(a, p, ext, cb, f);
                        } else {
                            cb.abrir(f);
                        }
                    }
                })
                .setNegativeButton("Fechar", null)
                .create();
        dialogo.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                dialogo.getListView().setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
                    public boolean onItemLongClick(AdapterView<?> av, View v, int i, long id) {
                        File f = itens.get(i);
                        if (f == null || f.isDirectory()) return false;
                        alternarFavorito(a, p, f);
                        cb.favoritosMudaram();
                        dialogo.dismiss();
                        mostrar(a, p, ext, cb, pasta);
                        return true;
                    }
                });
            }
        });
        dialogo.show();
    }

    static boolean combina(File f, String[] ext) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        for (String e : ext) if (n.endsWith(e)) return true;
        return false;
    }
}
