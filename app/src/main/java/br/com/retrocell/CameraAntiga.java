package br.com.retrocell;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.TextureView;
import android.view.View;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.function.Consumer;

/** Câmera dentro do visor. A imagem do visor é verde, mas a foto é salva colorida. */
@SuppressWarnings("deprecation") // a API simples de câmera basta aqui e funciona em todas as versões
@SuppressLint("ViewConstructor")
final class CameraAntiga extends TextureView implements TextureView.SurfaceTextureListener {
    private final Consumer<String> aviso;
    private Camera camera;
    private boolean fotografando;

    CameraAntiga(Context c, Consumer<String> aviso) {
        super(c);
        this.aviso = aviso;
        Paint verde = new Paint();
        verde.setColorFilter(VisorView.filtroVerde());
        setLayerType(View.LAYER_TYPE_HARDWARE, verde);
        setSurfaceTextureListener(this);
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
        try {
            abrir(s, w, h);
        } catch (IOException | RuntimeException e) {
            fechar();
            aviso.accept("Câmera indisponível");
        }
    }

    private void abrir(SurfaceTexture s, int w, int h) throws IOException {
        int traseira = -1;
        Camera.CameraInfo info = new Camera.CameraInfo();
        for (int i = 0; i < Camera.getNumberOfCameras() && traseira < 0; i++) {
            Camera.getCameraInfo(i, info);
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) traseira = i;
        }
        if (traseira < 0) throw new IOException("sem câmera traseira");
        camera = Camera.open(traseira);
        Camera.Parameters p = camera.getParameters();
        Camera.Size previa = escolher(p.getSupportedPreviewSizes(), 1280);
        Camera.Size foto = escolher(p.getSupportedPictureSizes(), 4000);
        p.setPreviewSize(previa.width, previa.height);
        p.setPictureSize(foto.width, foto.height);
        p.setRotation(info.orientation);
        List<String> focos = p.getSupportedFocusModes();
        if (focos != null && focos.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
            p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
        }
        camera.setParameters(p);
        camera.setDisplayOrientation(info.orientation);

        // preenche o visor sem deformar: corta o que sobra
        boolean deitada = info.orientation % 180 == 0;
        float iw = deitada ? previa.width : previa.height, ih = deitada ? previa.height : previa.width;
        float escala = Math.max(w / iw, h / ih);
        Matrix m = new Matrix();
        m.setScale(iw * escala / w, ih * escala / h, w / 2f, h / 2f);
        setTransform(m);

        camera.setPreviewTexture(s);
        camera.startPreview();
    }

    /** A maior opção 4:3 até o limite; sem 4:3, a maior até o limite. */
    private static Camera.Size escolher(List<Camera.Size> opcoes, int maximo) {
        Camera.Size melhor = null;
        int nota = -1;
        for (Camera.Size s : opcoes) {
            if (s.width > maximo) continue;
            int n = s.width + (s.width * 3 == s.height * 4 ? 100_000 : 0);
            if (n > nota) {
                nota = n;
                melhor = s;
            }
        }
        return melhor == null ? opcoes.get(0) : melhor;
    }

    void fotografar() {
        if (camera == null || fotografando) return;
        fotografando = true;
        try {
            camera.takePicture(null, null, (dados, cam) -> {
                fotografando = false;
                if (cam == camera) cam.startPreview();
                Context app = getContext().getApplicationContext();
                new Thread(() -> {
                    String resultado = salvar(app, dados) ? "Foto salva!" : "Não foi possível salvar";
                    new Handler(Looper.getMainLooper()).post(() -> aviso.accept(resultado));
                }).start();
            });
        } catch (RuntimeException e) {
            fotografando = false;
            aviso.accept("Tente de novo");
        }
    }

    private static boolean salvar(Context c, byte[] dados) {
        ContentResolver r = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, "RetroCell_" + System.currentTimeMillis() + ".jpg");
        v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/RetroCell");
        Uri uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) return false;
        try (OutputStream o = r.openOutputStream(uri)) {
            if (o == null) return false;
            o.write(dados);
            return true;
        } catch (IOException e) {
            r.delete(uri, null, null);
            return false;
        }
    }

    void fechar() {
        fotografando = false;
        if (camera == null) return;
        camera.release();
        camera = null;
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
        fechar();
        return true;
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture s) {}
}
