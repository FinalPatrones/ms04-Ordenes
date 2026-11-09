package co.edu.udistrital.accionesud.ordenes.dominio;

public final class ContextoTransicionOrden {

    private final boolean estadoBrokerVerificado;
    private final boolean brokerAcepto;
    private final boolean remanenteConservado;
    private final boolean cancelacionSinEjecuciones;

    private ContextoTransicionOrden(boolean estadoBrokerVerificado, boolean brokerAcepto,
            boolean remanenteConservado, boolean cancelacionSinEjecuciones) {
        this.estadoBrokerVerificado = estadoBrokerVerificado;
        this.brokerAcepto = brokerAcepto;
        this.remanenteConservado = remanenteConservado;
        this.cancelacionSinEjecuciones = cancelacionSinEjecuciones;
    }

    public static ContextoTransicionOrden sinCondicionesEspeciales() {
        return new ContextoTransicionOrden(false, false, false, false);
    }

    public static ContextoTransicionOrden antesDeAceptacionDelBroker() {
        return new ContextoTransicionOrden(true, false, false, false);
    }

    public static ContextoTransicionOrden cancelacionDeOrdenEnviada() {
        return new ContextoTransicionOrden(true, true, false, true);
    }

    public static ContextoTransicionOrden cancelacionDeRemanente() {
        return new ContextoTransicionOrden(true, true, true, false);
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

    public boolean cancelacionSinEjecuciones() {
        return cancelacionSinEjecuciones;
    }
}
