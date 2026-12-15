package br.com.marcio.leitorpdf;

import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Procura arquivos por extensão na memória interna e no cartão SD. */
final class Busca {
    private Busca() {}

    static List<File> procurar(String[] extensoes) {
        List<File> achados = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (File raiz : raizes()) {
            varrer(raiz, extensoes, achados, vistos, 0);
        }
        return achados;
    }

    static List<File> raizes() {
        List<File> lista = new ArrayList<>();
        lista.add(Environment.getExternalStorageDirectory());
        String[] extras = {"/storage/sdcard1", "/storage/extSdCard", "/mnt/extSdCard",
                "/storage/external_SD", "/mnt/sdcard2", "/storage/usbdisk"};
        for (String c : extras) lista.add(new File(c));
        File storage = new File("/storage");
        File[] filhos = storage.listFiles();
        if (filhos != null) for (File f : filhos) lista.add(f);
        return lista;
    }

    private static void varrer(File pasta, String[] ext, List<File> achados, Set<String> vistos, int nivel) {
        if (pasta == null || nivel > 10 || !pasta.isDirectory() || !pasta.canRead()) return;
        String real;
        try {
            real = pasta.getCanonicalPath();
        } catch (Exception e) {
            return;
        }
        if (!vistos.add(real)) return;
        String nome = pasta.getName();
        if (nivel > 0 && (nome.startsWith(".") || nome.equals("Android") || nome.equals("legacy") || nome.equals("LOST.DIR"))) return;
        File[] itens = pasta.listFiles();
        if (itens == null) return;
        for (File f : itens) {
            if (f.isDirectory()) {
                varrer(f, ext, achados, vistos, nivel + 1);
            } else {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (n.startsWith(".")) continue;
                for (String e : ext) {
                    if (n.endsWith(e)) {
                        // O mesmo arquivo pode aparecer por dois caminhos (ex.: /sdcard e /storage/emulated/0)
                        String chave = "arq:" + f.getName() + "|" + f.length() + "|" + f.lastModified();
                        if (vistos.add(chave)) achados.add(f);
                        break;
                    }
                }
            }
        }
    }

    static String tamanho(long bytes) {
        if (bytes >= 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024 * 1024));
        if (bytes >= 1024L * 1024) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024));
        return Math.max(1, bytes / 1024) + " KB";
    }
}
