package cloud.bigfito.rag.service.copiloto.herramientas;

import java.util.concurrent.atomic.AtomicInteger;

/** Límite compartido por todas las herramientas de un mismo turno. */
public final class ContadorHerramientas {

    private final int maximo;
    private final AtomicInteger intentos = new AtomicInteger();

    public ContadorHerramientas(int maximo) {
        this.maximo = Math.max(1, maximo);
    }

    public boolean intentar() {
        return intentos.incrementAndGet() <= maximo;
    }

    public int maximo() {
        return maximo;
    }

    public int intentos() {
        return intentos.get();
    }
}
