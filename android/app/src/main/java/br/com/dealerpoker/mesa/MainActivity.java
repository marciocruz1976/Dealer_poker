package br.com.dealerpoker.mesa;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * App da mesa: pede o final do IP do servidor e mostra a tela da mesa
 * (http://IP:PORTA/mesa.html) em tela cheia, com a tela sempre acesa.
 * Não usa nenhum serviço do Google nem o navegador do aparelho.
 */
public class MainActivity extends Activity {

    private static final String ENTRADA = "file:///android_asset/entrada.html";

    private WebView web;
    private SharedPreferences prefs;

    // Recado para a tela de entrada (ex.: "não conectou") e se deve abrir sozinha
    private String mensagemPendente = "";
    private boolean podeAbrirSozinho = true;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);

        prefs = getSharedPreferences("mesa", MODE_PRIVATE);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#03300B"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);

        web.addJavascriptInterface(new Ponte(), "App");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return false; // tudo abre dentro do app
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int codigo, String descricao, String urlQueFalhou) {
                // Não conectou no servidor: volta para a tela de entrada com um aviso
                if (urlQueFalhou != null && urlQueFalhou.startsWith("http")) {
                    mensagemPendente = "Não consegui abrir a mesa em " + ultimoIp()
                            + ". Confira se o servidor está ligado e se o tablet está no mesmo Wi-Fi.";
                    podeAbrirSozinho = false;
                    view.loadUrl(ENTRADA);
                }
            }
        });

        setContentView(web);
        telaCheia();
        web.loadUrl(ENTRADA);
    }

    private String ultimoIp() {
        return prefs.getString("ip", "");
    }

    private void telaCheia() {
        if (Build.VERSION.SDK_INT >= 19) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LOW_PROFILE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean temFoco) {
        super.onWindowFocusChanged(temFoco);
        if (temFoco) telaCheia();
    }

    // Botão "voltar": da mesa volta para a entrada (para trocar o IP); da entrada, fecha o app
    @Override
    public boolean onKeyDown(int tecla, KeyEvent evento) {
        if (tecla == KeyEvent.KEYCODE_BACK) {
            String atual = web.getUrl();
            if (atual != null && atual.startsWith("http")) {
                podeAbrirSozinho = false;
                mensagemPendente = "";
                web.loadUrl(ENTRADA);
                return true;
            }
        }
        return super.onKeyDown(tecla, evento);
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }

    /** Métodos que a tela de entrada (entrada.html) chama como App.xxx() */
    private class Ponte {
        @JavascriptInterface
        public String ultimoIp() {
            return prefs.getString("ip", "");
        }

        @JavascriptInterface
        public String prefixo() {
            return prefs.getString("prefixo", "192.168.1.");
        }

        @JavascriptInterface
        public String porta() {
            return prefs.getString("porta", "3000");
        }

        @JavascriptInterface
        public void salvarAjustes(String prefixo, String porta) {
            prefs.edit().putString("prefixo", prefixo).putString("porta", porta).apply();
        }

        @JavascriptInterface
        public String mensagem() {
            String m = mensagemPendente;
            mensagemPendente = "";
            return m;
        }

        @JavascriptInterface
        public boolean podeAbrirSozinho() {
            boolean pode = podeAbrirSozinho;
            podeAbrirSozinho = false; // só na primeira vez que o app abre
            return pode;
        }

        @JavascriptInterface
        public void abrir(final String ip) {
            String[] partes = ip.split("\\.");
            String prefixo = partes.length == 4 ? partes[0] + "." + partes[1] + "." + partes[2] + "." : prefixo();
            prefs.edit().putString("ip", ip).putString("prefixo", prefixo).apply();
            final String url = "http://" + ip + ":" + porta() + "/mesa.html";
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    web.loadUrl(url);
                }
            });
        }
    }
}
