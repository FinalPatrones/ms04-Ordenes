package co.edu.udistrital.accionesud.ordenes.dominio;

public final class ContextoTransicionOrden {

    private final boolean estadoBrokerVerificado;
    private final boolean brokerAcepto;
    private final boolean remanenteConservado;

    private ContextoTransicionOrden(boolean estadoBrokerVerificado, boolean brokerAcepto,
            boolean remanenteConservado) {
        this.estadoBrokerVerificado = estadoBrokerVerificado;
        this.brokerAcepto = brokerAcepto;
        this.remanenteConservado = remanenteConservado;
    }

    public static ContextoTransicionOrden sinCondicionesEspeciales() {
        return new ContextoTransicionOrden(false, false, false);
    }

    public static ContextoTransicionOrden antesDeAceptacionDelBroker() {
        return new ContextoTransicionOrden(true, false, false);
    }

    public static ContextoTransicionOrden cancelacionDeRemanente() {
        return new ContextoTransicionOrden(true, true, true);
    }

    public boolean estadoBrokerVerificado() {
        return estadoBrokerVerificado;
    }

    public boolean brokerAcepto() {
        return brokerAcepto;
    }

    public boolean remanenteConservado() {
        return remanenteConservado;
    }
}
