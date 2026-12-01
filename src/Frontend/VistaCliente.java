package Frontend;
import Backend.GestorListaDeseos;
import Backend.Inventario;
import Backend.Producto;
import Backend.Sistema;
import Backend.Usuario;
import Backend.Carrito;
import Backend.ConexionServidor;
import Backend.GeminiAPIClient;
import Backend.Cupon;
import Backend.GestorCupones;
import Backend.GestorOfertas;
import Backend.TemporizadorCarrito;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.util.ArrayList;

import java.util.List;
import java.util.Map;


public class VistaCliente extends BaseFrame {

    // =========================================================
    // VARIABLES Y COLORES GLOBALES
    // =========================================================
    private static final Color FONDO = new Color(238, 243, 249);
    private static final Color NAVY = new Color(19, 40, 72);
    private static final Color AZUL = new Color(30, 105, 210);
    private static final Color AZUL_SUAVE = new Color(224, 235, 248);
    private static final Color GRIS = new Color(100, 110, 125);

    // --- COMPONENTES VISUALES ---
    private JTextField txtBuscar;
    private JPanel gridProductos;
    private JLabel lblCantidad;
    private JPanel panelArticulosCarrito;
    private JLabel lblTemporizadorCarrito;
    private javax.swing.Timer timerOfertas;
    private JButton btnTabDeseos;
    private JPanel gridDeseos;

    private CardLayout gestorVistas;
    private final GestorListaDeseos gestorDeseos;
    private JPanel panelContenedorVistas;
    private JButton btnTabTienda;
    private JButton btnTabCarrito;

    private JLabel lblCarritoTitulo;
    private JLabel lblSubtotalCarrito;
    private JLabel lblDescuentoCarrito;
    private JLabel lblSubtotalNetoCarrito;
    private JLabel lblIvaCarrito;
    private JLabel lblTotalCarrito;

    private JTextField txtCupon;
    private JButton btnAplicarCupon;

    private JButton btnComprar;
    private JButton btnVaciarCarrito;



    // --- LÓGICA DE NEGOCIO Y RED ---
    private final Carrito carrito;
    private final ConexionServidor conexionServidor;
    private final GestorCupones gestorCupones;
    private final GestorOfertas gestorOfertas;
    private final Backend.GestorDespacho gestorDespacho = new Backend.GestorDespacho();
    private final List<GeminiAPIClient.ConversationTurn> historialChat = new ArrayList<>();
    private String infoDespachoCompraPendiente = "";
    private Cupon cuponAplicado;
    private Backend.Compra compraPendiente;
    private java.util.List<String> articulosCompraPendiente;

    private Map<Producto, Integer> productosComprobantePendiente;

    private TemporizadorCarrito temporizadorCarrito;

    private double subtotalOriginalCompraPendiente;
    private double descuentoCompraPendiente;
    private double subtotalCompraPendiente;
    private double ivaCompraPendiente;
    private double totalCompraPendiente;

    private String codigoCuponCompraPendiente = "";

    private boolean compraEnProceso = false;

    // --- FILTROS Y DATOS TEMPORALES ---
    private String rutCompra = "";
    private String categoriaFiltro = "Todas";
    private double precioMinimo = -1;
    private double precioMaximo = -1;
    private final Map<String, ImageIcon> cacheImagenes = new java.util.HashMap<>();

    // =========================================================
    // CONSTRUCTOR
    // =========================================================
    public VistaCliente(Inventario inventario, Sistema sistema) {
        super("NexoMarket - Cliente", inventario, sistema);

        this.carrito = new Carrito(inventario);
        this.conexionServidor = new ConexionServidor();
        this.gestorCupones = new GestorCupones();
        this.gestorOfertas = new GestorOfertas(false);
        this.timerOfertas =
                new javax.swing.Timer(
                        5000,
                        e -> {
                            actualizarProductos();
                            actualizarCarrito();
                        }
                );

        this.timerOfertas.start();
        this.cuponAplicado = null;

        this.gestorDeseos = new GestorListaDeseos();

        //Inicializar Temporizador
        this.temporizadorCarrito = new TemporizadorCarrito(new TemporizadorCarrito.EventoTemporizador() {
            @Override
            public void alActualizarTiempo(String tiempoFormateado, int segundosRestantes) {
                SwingUtilities.invokeLater(() -> {
                    if (lblTemporizadorCarrito != null) {
                        lblTemporizadorCarrito.setText("⏳ Expira en: " + tiempoFormateado);
                        // Cambia a amarillo/naranja cuando falta 1 minuto o menos
                        if (segundosRestantes <= 60) {
                            lblTemporizadorCarrito.setForeground(new Color(255, 210, 90));
                        } else {
                            lblTemporizadorCarrito.setForeground(new Color(205, 215, 230));
                        }
                    }
                });
            }

            @Override
            public void alFaltarUnMinuto() {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                        VistaCliente.this,
                        "¡Atención! Tu carrito expirará en 1 minuto si no realizas cambios o confirmas tu compra.",
                        "Carrito por expirar",
                        JOptionPane.WARNING_MESSAGE
                ));
            }

            @Override
            public void alExpirar() {
                SwingUtilities.invokeLater(() -> liberarCarritoPorExpiracion());
            }
        });
        // --- CONEXIÓN: Configurar qué hacer al recibir un mensaje ---
        conexionServidor.setReceptorMensajes(mensaje -> procesarMensajeServidor(mensaje));
        conexionServidor.conectar();

        setSize(1200, 720);

        if (conexionServidor.estaConectado()) {
            conexionServidor.solicitarStockActual();
            conexionServidor.solicitarOfertas();
            if (obtenerIdentificadorUsuario() != null) {
                conexionServidor.enviarMensaje("IDENTIFICAR_USUARIO;" + obtenerIdentificadorUsuario());
            }
        }
    }

    // =========================================================
    // MÉTODO PRINCIPAL DE DIBUJO DE LA PANTALLA
    // =========================================================
    @Override
    public void mostrar() {
        setLayout(new BorderLayout());
        getContentPane().setBackground(FONDO);

        // --- PANELES PRINCIPALES ---
        add(crearCabecera(), BorderLayout.NORTH);

        gestorVistas = new CardLayout();
        panelContenedorVistas = new JPanel(gestorVistas);
        panelContenedorVistas.setBackground(FONDO);
        panelContenedorVistas.setBorder(new EmptyBorder(15, 18, 18, 18));

        panelContenedorVistas.add(crearCatalogo(), "VISTA_TIENDA");
        panelContenedorVistas.add(crearVistaCarritoDashboard(), "VISTA_CARRITO");
        panelContenedorVistas.add(crearVistaDeseosDashboard(), "VISTA_DESEOS");
        add(panelContenedorVistas, BorderLayout.CENTER);
        add(crearAccesoChat(), BorderLayout.SOUTH);


        txtBuscar.addKeyListener(new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                actualizarProductos();
            }
        });
        cambiarVistaCliente("VISTA_TIENDA");
        actualizarProductos();
        setVisible(true);
    }

    private JPanel crearAccesoChat() {
        JPanel contenedor = new JPanel(new FlowLayout(FlowLayout.LEFT, 18, 0));
        contenedor.setOpaque(false);
        contenedor.setBorder(new EmptyBorder(0, 18, 10, 0));

        JButton botonChat = new JButton("\u2191");
        botonChat.setFont(new Font("SansSerif", Font.BOLD, 22));
        botonChat.setForeground(NAVY);
        botonChat.setBackground(Color.WHITE);
        botonChat.setBorder(BorderFactory.createLineBorder(new Color(180, 190, 205)));
        botonChat.setFocusPainted(false);
        botonChat.setToolTipText("Abrir chat con Asistente");
        botonChat.setPreferredSize(new Dimension(44, 38));
        botonChat.setCursor(new Cursor(Cursor.HAND_CURSOR));
        botonChat.addActionListener(e -> mostrarChatGemini());

        contenedor.add(botonChat);
        return contenedor;
    }

    private void mostrarChatGemini() {
        JDialog dialogo = new JDialog(this, false);
        dialogo.setUndecorated(true);
        dialogo.setSize(390, 500);
        dialogo.setLayout(new BorderLayout());
        dialogo.getContentPane().setBackground(FONDO);

        JPanel cabecera = new JPanel(new BorderLayout());
        cabecera.setBackground(NAVY);
        cabecera.setBorder(new EmptyBorder(10, 15, 10, 8));
        Point[] posicionInicial = {null};
        MouseAdapter arrastre = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent evento) {
                posicionInicial[0] = evento.getLocationOnScreen();
            }

            @Override
            public void mouseDragged(MouseEvent evento) {
                if (posicionInicial[0] == null) {
                    return;
                }
                Point posicionActual = evento.getLocationOnScreen();
                dialogo.setLocation(
                        dialogo.getX() + posicionActual.x - posicionInicial[0].x,
                        dialogo.getY() + posicionActual.y - posicionInicial[0].y
                );
                posicionInicial[0] = posicionActual;
            }
        };
        cabecera.addMouseListener(arrastre);
        cabecera.addMouseMotionListener(arrastre);

        JLabel titulo = new JLabel("Asistente");
        titulo.setFont(new Font("SansSerif", Font.BOLD, 16));
        titulo.setForeground(Color.WHITE);
        titulo.addMouseListener(arrastre);
        titulo.addMouseMotionListener(arrastre);
        cabecera.add(titulo, BorderLayout.WEST);

        JButton cerrar = new JButton("X");
        cerrar.setFont(new Font("SansSerif", Font.BOLD, 14));
        cerrar.setText("X");
        cerrar.setForeground(Color.WHITE);
        cerrar.setBackground(new Color(215, 60, 70));
        cerrar.setBorderPainted(false);
        cerrar.setFocusPainted(false);
        cerrar.setContentAreaFilled(true);
        cerrar.setMargin(new Insets(0, 0, 0, 0));
        cerrar.setPreferredSize(new Dimension(38, 30));
        cerrar.setCursor(new Cursor(Cursor.HAND_CURSOR));
        cerrar.addActionListener(e -> dialogo.dispose());
        cabecera.add(cerrar, BorderLayout.EAST);
        dialogo.add(cabecera, BorderLayout.NORTH);

        JPanel mensajes = new JPanel();
        mensajes.setLayout(new BoxLayout(mensajes, BoxLayout.Y_AXIS));
        mensajes.setBackground(Color.WHITE);
        mensajes.setBorder(new EmptyBorder(10, 10, 10, 10));
        JScrollPane scroll = new JScrollPane(mensajes);
        scroll.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        scroll.getVerticalScrollBar().setUnitIncrement(14);
        configurarBarraScroll(scroll);
        for (GeminiAPIClient.ConversationTurn turno : historialChat) {
            mensajes.add(turno.isUser()
                    ? crearBurbujaMensaje("Tú", turno.getText(), true)
                    : crearBurbujaRespuesta(turno.getText()));
        }
        dialogo.add(scroll, BorderLayout.CENTER);

        JTextField entrada = new JTextField();
        entrada.setFont(new Font("SansSerif", Font.PLAIN, 13));
        entrada.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(180, 190, 205)),
                new EmptyBorder(8, 10, 8, 10)
        ));
        JButton enviar = crearBoton("Enviar", AZUL);
        enviar.setPreferredSize(new Dimension(85, 38));

        JPanel panelEntrada = new JPanel(new BorderLayout(8, 0));
        panelEntrada.setOpaque(false);
        panelEntrada.setBorder(new EmptyBorder(10, 10, 10, 10));
        panelEntrada.add(entrada, BorderLayout.CENTER);
        panelEntrada.add(enviar, BorderLayout.EAST);
        dialogo.add(panelEntrada, BorderLayout.SOUTH);

        Runnable enviarMensaje = () -> {
            String prompt = entrada.getText().trim();
            if (prompt.isEmpty()) {
                return;
            }

            entrada.setText("");
            enviar.setEnabled(false);
            mensajes.add(crearBurbujaMensaje("Tú", prompt, true));
            JPanel cargando = crearBurbujaMensaje("Asistente", "Está escribiendo...", false);
            mensajes.add(cargando);
            mensajes.revalidate();
            desplazarChatAlFinal(scroll);
            List<GeminiAPIClient.ConversationTurn> historialActual =
                    new ArrayList<>(historialChat);

            new SwingWorker<String, Void>() {
                @Override
                protected String doInBackground() throws Exception {
                    return GeminiAPIClient.callStoreAssistant(
                            prompt,
                            inventario.getProductos(),
                            inventario.getCategoriasDisponibles(),
                            historialActual
                    );
                }

                @Override
                protected void done() {
                    try {
                        String respuesta = get();
                        historialChat.add(GeminiAPIClient.ConversationTurn.user(prompt));
                        historialChat.add(GeminiAPIClient.ConversationTurn.assistant(respuesta));
                        mensajes.remove(cargando);
                        mensajes.add(crearBurbujaRespuesta(respuesta));
                    } catch (Exception exception) {
                        mensajes.remove(cargando);
                        mensajes.add(crearBurbujaMensaje(
                                "Asistente",
                                "No se pudo obtener una respuesta. " + exception.getMessage(),
                                false
                        ));
                    } finally {
                        enviar.setEnabled(true);
                        entrada.requestFocusInWindow();
                        mensajes.revalidate();
                        desplazarChatAlFinal(scroll);
                    }
                }
            }.execute();
        };

        enviar.addActionListener(e -> enviarMensaje.run());
        entrada.addActionListener(e -> enviarMensaje.run());

        dialogo.setLocation(
                getX() + 20,
                getY() + getHeight() - dialogo.getHeight() - 55
        );
        dialogo.setVisible(true);
        entrada.requestFocusInWindow();
    }

    private JPanel crearBurbujaMensaje(String autor, String texto, boolean delUsuario) {
        JPanel fila = new JPanel(new FlowLayout(
                delUsuario ? FlowLayout.RIGHT : FlowLayout.LEFT, 0, 4));
        fila.setOpaque(false);
        fila.setAlignmentX(Component.LEFT_ALIGNMENT);

        Color colorBurbuja = delUsuario ? AZUL_SUAVE : new Color(238, 243, 249);
        Color colorBorde = delUsuario
                ? new Color(190, 210, 235)
                : new Color(215, 222, 232);
        JPanel burbuja = new JPanel(new BorderLayout(0, 4)) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(
                        RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON
                );
                g2.setColor(colorBurbuja);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g2.setColor(colorBorde);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
                g2.dispose();
            }
        };
        burbuja.setOpaque(false);
        burbuja.setBorder(new EmptyBorder(9, 11, 9, 11));
        burbuja.setMaximumSize(new Dimension(320, Integer.MAX_VALUE));

        JLabel etiquetaAutor = new JLabel(autor);
        etiquetaAutor.setFont(new Font("SansSerif", Font.BOLD, 12));
        etiquetaAutor.setForeground(delUsuario ? NAVY : AZUL);
        burbuja.add(etiquetaAutor, BorderLayout.NORTH);

        burbuja.add(crearContenidoMensaje(texto), BorderLayout.CENTER);

        fila.add(burbuja);
        return fila;
    }

    private JPanel crearBurbujaRespuesta(String respuesta) {
        JPanel fila = crearBurbujaMensaje("Asistente", respuesta, false);
        JPanel burbuja = (JPanel) fila.getComponent(0);
        BorderLayout layoutBurbuja = (BorderLayout) burbuja.getLayout();
        burbuja.remove(layoutBurbuja.getLayoutComponent(BorderLayout.CENTER));

        JPanel contenido = new JPanel();
        contenido.setOpaque(false);
        contenido.setLayout(new BoxLayout(contenido, BoxLayout.Y_AXIS));
        contenido.setAlignmentX(Component.LEFT_ALIGNMENT);
        burbuja.add(contenido, BorderLayout.CENTER);

        List<Producto> pendientes = new ArrayList<>(inventario.getProductos());
        String respuestaNormalizada = respuesta.toLowerCase();
        int cursor = 0;
        while (cursor < respuesta.length()) {
            Producto siguiente = null;
            int posicionSiguiente = -1;

            for (Producto producto : pendientes) {
                String nombre = producto.getNombre();
                if (nombre == null || nombre.trim().isEmpty()) {
                    continue;
                }

                int posicion = respuestaNormalizada.indexOf(nombre.toLowerCase(), cursor);
                if (posicion >= 0 && (posicionSiguiente < 0
                        || posicion < posicionSiguiente
                        || (posicion == posicionSiguiente
                        && nombre.length() > siguiente.getNombre().length()))) {
                    siguiente = producto;
                    posicionSiguiente = posicion;
                }
            }

            if (siguiente == null) {
                break;
            }

            int finNombreProducto = posicionSiguiente + siguiente.getNombre().length();
            agregarTextoBurbuja(contenido, respuesta.substring(cursor, finNombreProducto));
            JButton agregar = crearBoton("Agregar al carrito", AZUL);
            agregar.setAlignmentX(Component.LEFT_ALIGNMENT);
            agregar.setPreferredSize(new Dimension(170, 32));
            agregar.setMaximumSize(new Dimension(170, 32));
            Producto productoBoton = siguiente;
            agregar.addActionListener(e -> agregarAlCarrito(productoBoton));
            contenido.add(agregar);
            contenido.add(Box.createRigidArea(new Dimension(0, 5)));

            cursor = finNombreProducto;
            pendientes.remove(siguiente);
        }

        agregarTextoBurbuja(contenido, respuesta.substring(cursor));
        return fila;
    }

    private void agregarTextoBurbuja(JPanel contenido, String texto) {
        if (!texto.isEmpty()) {
            contenido.add(crearContenidoMensaje(texto));
        }
    }

    private JTextArea crearContenidoMensaje(String texto) {
        JTextArea contenido = new JTextArea(texto);
        contenido.setEditable(false);
        contenido.setLineWrap(true);
        contenido.setWrapStyleWord(true);
        contenido.setColumns(25);
        contenido.setFont(new Font("SansSerif", Font.PLAIN, 13));
        contenido.setForeground(NAVY);
        contenido.setOpaque(false);
        contenido.setBorder(null);
        contenido.setRows(contarFilasTexto(
                texto,
                contenido.getFontMetrics(contenido.getFont()),
                230
        ));
        contenido.setAlignmentX(Component.LEFT_ALIGNMENT);
        return contenido;
    }

    private int contarFilasTexto(String texto, FontMetrics metricas, int anchoMaximo) {
        int filas = 0;
        int anchoFila = 0;

        for (int i = 0; i < texto.length(); i++) {
            char caracter = texto.charAt(i);
            if (caracter == '\n') {
                filas++;
                anchoFila = 0;
                continue;
            }

            int anchoCaracter = metricas.charWidth(caracter);
            if (anchoFila > 0 && anchoFila + anchoCaracter > anchoMaximo) {
                filas++;
                anchoFila = 0;
                if (Character.isWhitespace(caracter)) {
                    continue;
                }
            }
            anchoFila += anchoCaracter;
        }

        return Math.max(1, filas + (anchoFila > 0 ? 1 : 0));
    }

    private void desplazarChatAlFinal(JScrollPane scroll) {
        SwingUtilities.invokeLater(() ->
                scroll.getVerticalScrollBar().setValue(
                        scroll.getVerticalScrollBar().getMaximum()));
    }

    // =========================================================
    // 1. ZONA DE CABECERA (Logo, Buscador, Botones)
    // =========================================================
    private JPanel crearCabecera() {
        JPanel contenedor = new JPanel(new BorderLayout());
        contenedor.setBackground(Color.WHITE);

        JPanel cabecera = new JPanel(new BorderLayout(15, 0));
        cabecera.setBackground(Color.WHITE);
        cabecera.setBorder(new EmptyBorder(8, 20, 8, 20));

        // --- SECCIÓN: LOGO ---
        JLabel lblLogo = new JLabel();
        ImageIcon logo = cargarLogo();
        if (logo != null) {
            lblLogo.setIcon(logo);
        } else {
            lblLogo.setText("NEXOMARKET");
            lblLogo.setFont(new Font("SansSerif", Font.BOLD, 23));
            lblLogo.setForeground(NAVY);
        }

        // --- SECCIÓN: BUSCADOR ---
        txtBuscar = new JTextField();
        txtBuscar.setFont(new Font("SansSerif", Font.PLAIN, 15));
        txtBuscar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(180, 190, 205)),
                new EmptyBorder(9, 12, 9, 12)
        ));

        JPanel panelBusqueda = new JPanel(new BorderLayout());
        panelBusqueda.setOpaque(false);
        panelBusqueda.setBorder(new EmptyBorder(15, 0, 15, 0));
        panelBusqueda.add(txtBuscar, BorderLayout.CENTER);

        // --- SECCIÓN: BOTONES DERECHA ---
        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        acciones.setOpaque(false);

        // --- BOTÓN: Filtrar ---
        JButton btnFiltrar = crearBoton("Filtrar", AZUL);
        btnFiltrar.setPreferredSize(new Dimension(110, 45));
        btnFiltrar.addActionListener(e -> mostrarFiltros());

        // --- BOTÓN: Iniciar Sesión / Perfil ---
        JButton btnLogin = crearBoton("Iniciar sesión", NAVY);
        btnLogin.setPreferredSize(new Dimension(140, 45));

        btnLogin.addActionListener(e -> {
            Usuario usuarioActual = sistema.getUsuarioActual();
            if (usuarioActual == null) {
                // --- ABRIR: Login ---
                VistaLogin dialogoLogin = new VistaLogin(this, sistema);
                dialogoLogin.mostrar();

                Usuario user = dialogoLogin.getUsuarioLogeado();
                if (user != null) {
                    if (user.getTipoUsuario().equals("Administrador")) {
                        // --- REDIRECCIÓN: Vista Admin ---
                        conexionServidor.cerrarConexion();
                        this.dispose();
                        VistaPrincipalTienda adminVista = new VistaPrincipalTienda(inventario, sistema);
                        adminVista.mostrar();
                    } else {
                        btnLogin.setText("👤 Hola, " + user.getNombre());
                        if (conexionServidor.estaConectado() && obtenerIdentificadorUsuario() != null) {
                            conexionServidor.enviarMensaje("IDENTIFICAR_USUARIO;" + obtenerIdentificadorUsuario());
                        }
                        actualizarProductos();
                        actualizarVistaDeseos();
                    }
                }
            } else {
                // --- ABRIR: Mi Perfil ---
                DialogoPerfil dialogoPerfil = new DialogoPerfil(this, sistema, inventario, usuarioActual);
                dialogoPerfil.mostrar();
                if (dialogoPerfil.isCerroSesion()) {
                    btnLogin.setText("Iniciar sesión");
                    if (conexionServidor.estaConectado()) {
                        conexionServidor.enviarMensaje("CERRAR_SESION_USUARIO");
                    }
                    actualizarProductos();
                    actualizarVistaDeseos();
                } else {
                    btnLogin.setText("👤 Hola, " + usuarioActual.getNombre());
                }
            }
        });

        // --- BOTÓN: Configurar IP ---
        JButton btnConfiguracion = crearBoton("*", new Color(90, 105, 125));
        btnConfiguracion.setFont(new Font("SansSerif", Font.PLAIN, 23));
        btnConfiguracion.setToolTipText("Configurar IP del host");
        btnConfiguracion.setPreferredSize(new Dimension(45, 45));
        btnConfiguracion.addActionListener(e -> mostrarConfiguracionConexion());

        // --- ENSAMBLAJE CABECERA ---
        acciones.add(btnFiltrar);
        acciones.add(btnLogin);
        acciones.add(btnConfiguracion);

        cabecera.add(lblLogo, BorderLayout.WEST);
        cabecera.add(panelBusqueda, BorderLayout.CENTER);
        cabecera.add(acciones, BorderLayout.EAST);

        JPanel barraPestanas = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        barraPestanas.setBackground(Color.WHITE);
        barraPestanas.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(230, 236, 245)),
                new EmptyBorder(0, 20, 0, 20)
        ));

        btnTabTienda = crearBotonPestana("🛍️ Tienda", true);
        btnTabCarrito = crearBotonPestana("🛒 Mi Carrito (0)", false);

        btnTabTienda.addActionListener(e -> cambiarVistaCliente("VISTA_TIENDA"));
        btnTabCarrito.addActionListener(e -> cambiarVistaCliente("VISTA_CARRITO"));
        btnTabDeseos = crearBotonPestana("❤️ Lista de Deseos", false);
        btnTabDeseos.addActionListener(e -> {
            actualizarVistaDeseos();
            cambiarVistaCliente("VISTA_DESEOS");
        });

        barraPestanas.add(btnTabTienda);
        barraPestanas.add(btnTabCarrito);
        barraPestanas.add(btnTabDeseos);

        JPanel centroCabecera = new JPanel(new BorderLayout());
        centroCabecera.setOpaque(false);
        centroCabecera.add(cabecera, BorderLayout.NORTH);
        centroCabecera.add(barraPestanas, BorderLayout.SOUTH);

        JPanel franja = new JPanel();
        franja.setBackground(NAVY);
        franja.setPreferredSize(new Dimension(0, 4));

        contenedor.add(centroCabecera, BorderLayout.CENTER);
        contenedor.add(franja, BorderLayout.SOUTH);

        return contenedor;
    }

    // =========================================================
    // 2. ZONA CENTRAL (Catálogo de Productos)
    // =========================================================
    private JPanel crearCatalogo() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);

        // --- ENCABEZADO CATÁLOGO ---
        PanelRedondeado encabezado = new PanelRedondeado(12);
        encabezado.setBackground(NAVY);
        encabezado.setLayout(new BorderLayout());
        encabezado.setBorder(new EmptyBorder(9, 12, 9, 12));

        JLabel titulo = new JLabel("Productos");
        titulo.setFont(new Font("SansSerif", Font.BOLD, 20));
        titulo.setForeground(Color.WHITE);

        lblCantidad = new JLabel();
        lblCantidad.setForeground(new Color(205, 215, 230));

        encabezado.add(titulo, BorderLayout.WEST);
        encabezado.add(lblCantidad, BorderLayout.EAST);

        // --- GRILLA DE PRODUCTOS ---
        gridProductos = new JPanel(new GridLayout(0, 4, 14, 14));
        gridProductos.setOpaque(false);

        JPanel contenedor = new JPanel(new BorderLayout());
        contenedor.setOpaque(false);
        contenedor.setBorder(new EmptyBorder(12, 0, 0, 0));
        contenedor.add(gridProductos, BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(contenedor);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        configurarBarraScroll(scroll);

        panel.add(encabezado, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);

        return panel;
    }

    // =========================================================
    // 3. ZONA DERECHA (Panel del Carrito)
    // =========================================================
    private JPanel crearVistaCarritoDashboard() {
        JPanel vistaCarrito = new JPanel(new BorderLayout(18, 0));
        vistaCarrito.setOpaque(false);

        // ==========================================
        // COLUMNA IZQUIERDA: LISTA DE PRODUCTOS
        // ==========================================
        PanelRedondeado panelIzquierdo = new PanelRedondeado(18);
        panelIzquierdo.setBackground(Color.WHITE);
        panelIzquierdo.setLayout(new BorderLayout(0, 12));
        panelIzquierdo.setBorder(new EmptyBorder(16, 18, 16, 18));

        PanelRedondeado cabeceraLista = new PanelRedondeado(12);
        cabeceraLista.setBackground(NAVY);
        cabeceraLista.setLayout(new BorderLayout(10, 0));
        cabeceraLista.setBorder(new EmptyBorder(11, 15, 11, 15));

        lblCarritoTitulo = new JLabel("🛒 Mi Carrito (0)");
        lblCarritoTitulo.setFont(new Font("SansSerif", Font.BOLD, 18));
        lblCarritoTitulo.setForeground(Color.WHITE);

        lblTemporizadorCarrito = new JLabel("");
        lblTemporizadorCarrito.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblTemporizadorCarrito.setForeground(new Color(205, 215, 230));
        lblTemporizadorCarrito.setVisible(false);

        cabeceraLista.add(lblCarritoTitulo, BorderLayout.WEST);
        cabeceraLista.add(lblTemporizadorCarrito, BorderLayout.EAST);

        panelArticulosCarrito = new JPanel();
        panelArticulosCarrito.setOpaque(false);
        panelArticulosCarrito.setLayout(new BoxLayout(panelArticulosCarrito, BoxLayout.Y_AXIS));

        JScrollPane scrollCarrito = new JScrollPane(panelArticulosCarrito);
        scrollCarrito.setBorder(null);
        scrollCarrito.setOpaque(false);
        scrollCarrito.getViewport().setOpaque(false);
        scrollCarrito.getVerticalScrollBar().setUnitIncrement(14);
        configurarBarraScroll(scrollCarrito);

        panelIzquierdo.add(cabeceraLista, BorderLayout.NORTH);
        panelIzquierdo.add(scrollCarrito, BorderLayout.CENTER);

        // ==========================================
        // COLUMNA DERECHA: CUPÓN Y RESUMEN FINANCIERO
        // ==========================================
        PanelRedondeado panelDerecho = new PanelRedondeado(18);
        panelDerecho.setBackground(Color.WHITE);
        panelDerecho.setPreferredSize(new Dimension(360, 0));
        panelDerecho.setLayout(new BorderLayout());
        panelDerecho.setBorder(new EmptyBorder(18, 18, 18, 18));

        JPanel contenidoResumen = new JPanel();
        contenidoResumen.setOpaque(false);
        contenidoResumen.setLayout(new BoxLayout(contenidoResumen, BoxLayout.Y_AXIS));

        JLabel lblResumenTitulo = new JLabel("Resumen de compra");
        lblResumenTitulo.setFont(new Font("SansSerif", Font.BOLD, 18));
        lblResumenTitulo.setForeground(NAVY);
        lblResumenTitulo.setAlignmentX(Component.LEFT_ALIGNMENT);

        // Cupón
        JLabel lblCupon = new JLabel("🎟️ Cupón de descuento");
        lblCupon.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblCupon.setForeground(GRIS);
        lblCupon.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel filaCupon = new JPanel(new BorderLayout(8, 0));
        filaCupon.setOpaque(false);
        filaCupon.setAlignmentX(Component.LEFT_ALIGNMENT);
        filaCupon.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        txtCupon = new JTextField();
        txtCupon.setFont(new Font("SansSerif", Font.PLAIN, 14));
        txtCupon.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 210, 222)),
                new EmptyBorder(6, 10, 6, 10)
        ));

        btnAplicarCupon = crearBoton("Aplicar", NAVY);
        btnAplicarCupon.setPreferredSize(new Dimension(90, 36));
        btnAplicarCupon.addActionListener(e -> aplicarCupon());

        filaCupon.add(txtCupon, BorderLayout.CENTER);
        filaCupon.add(btnAplicarCupon, BorderLayout.EAST);

        // Caja de desglose
        PanelRedondeado cajaResumen = new PanelRedondeado(14);
        cajaResumen.setBackground(new Color(246, 249, 253));
        cajaResumen.setLayout(new BoxLayout(cajaResumen, BoxLayout.Y_AXIS));
        cajaResumen.setBorder(new EmptyBorder(14, 15, 14, 15));
        cajaResumen.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblSubtotalCarrito = new JLabel("$0");
        lblDescuentoCarrito = new JLabel("-$0");
        lblDescuentoCarrito.setForeground(new Color(35, 145, 85));
        lblSubtotalNetoCarrito = new JLabel("$0");
        lblIvaCarrito = new JLabel("$0");
        lblTotalCarrito = new JLabel("$0");

        cajaResumen.add(crearFilaResumen("Subtotal:", lblSubtotalCarrito, false));
        cajaResumen.add(Box.createRigidArea(new Dimension(0, 7)));
        cajaResumen.add(crearFilaResumen("Descuento:", lblDescuentoCarrito, false));
        cajaResumen.add(Box.createRigidArea(new Dimension(0, 7)));
        cajaResumen.add(crearFilaResumen("Subtotal neto:", lblSubtotalNetoCarrito, false));
        cajaResumen.add(Box.createRigidArea(new Dimension(0, 7)));
        cajaResumen.add(crearFilaResumen("IVA (19%):", lblIvaCarrito, false));
        cajaResumen.add(Box.createRigidArea(new Dimension(0, 10)));

        JSeparator separador = new JSeparator();
        separador.setForeground(new Color(215, 223, 234));
        separador.setMaximumSize(new Dimension(Integer.MAX_VALUE, 2));
        cajaResumen.add(separador);
        cajaResumen.add(Box.createRigidArea(new Dimension(0, 10)));

        cajaResumen.add(crearFilaResumen("Total a pagar:", lblTotalCarrito, true));

        // Botones
        btnComprar = crearBoton("Confirmar compra  →", AZUL);
        btnComprar.setFont(new Font("SansSerif", Font.BOLD, 15));
        btnComprar.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnComprar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        btnComprar.setPreferredSize(new Dimension(0, 44));
        btnComprar.setEnabled(false);
        btnComprar.addActionListener(e -> procederCompra());

        btnVaciarCarrito = crearBoton("Vaciar carrito", new Color(235, 87, 87));
        btnVaciarCarrito.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnVaciarCarrito.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnVaciarCarrito.setMaximumSize(new Dimension(Integer.MAX_VALUE, 35));
        btnVaciarCarrito.setPreferredSize(new Dimension(0, 35));
        btnVaciarCarrito.setEnabled(false);
        btnVaciarCarrito.addActionListener(e -> vaciarCarrito());

        JButton btnSeguirComprando = crearBoton("← Seguir comprando", new Color(100, 110, 125));
        btnSeguirComprando.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnSeguirComprando.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnSeguirComprando.setMaximumSize(new Dimension(Integer.MAX_VALUE, 35));
        btnSeguirComprando.setPreferredSize(new Dimension(0, 35));
        btnSeguirComprando.addActionListener(e -> cambiarVistaCliente("VISTA_TIENDA"));

        contenidoResumen.add(lblResumenTitulo);
        contenidoResumen.add(Box.createRigidArea(new Dimension(0, 14)));
        contenidoResumen.add(lblCupon);
        contenidoResumen.add(Box.createRigidArea(new Dimension(0, 5)));
        contenidoResumen.add(filaCupon);
        contenidoResumen.add(Box.createRigidArea(new Dimension(0, 16)));
        contenidoResumen.add(cajaResumen);
        contenidoResumen.add(Box.createRigidArea(new Dimension(0, 16)));
        contenidoResumen.add(btnComprar);
        contenidoResumen.add(Box.createRigidArea(new Dimension(0, 8)));
        contenidoResumen.add(btnVaciarCarrito);
        contenidoResumen.add(Box.createRigidArea(new Dimension(0, 8)));
        contenidoResumen.add(btnSeguirComprando);

        panelDerecho.add(contenidoResumen, BorderLayout.NORTH);

        vistaCarrito.add(panelIzquierdo, BorderLayout.CENTER);
        vistaCarrito.add(panelDerecho, BorderLayout.EAST);

        actualizarCarrito();
        return vistaCarrito;
    }

    private JPanel crearFilaResumen(String etiqueta, JLabel lblValor, boolean esTotal) {
        JPanel fila = new JPanel(new BorderLayout());
        fila.setOpaque(false);
        fila.setMaximumSize(new Dimension(Integer.MAX_VALUE, esTotal ? 24 : 18));

        JLabel lblIzq = new JLabel(etiqueta);
        if (esTotal) {
            lblIzq.setFont(new Font("SansSerif", Font.BOLD, 15));
            lblIzq.setForeground(NAVY);
            lblValor.setFont(new Font("SansSerif", Font.BOLD, 16));
            lblValor.setForeground(NAVY);
        } else {
            lblIzq.setFont(new Font("SansSerif", Font.PLAIN, 13));
            lblIzq.setForeground(GRIS);
            lblValor.setFont(new Font("SansSerif", Font.BOLD, 13));
            if (lblValor != lblDescuentoCarrito) {
                lblValor.setForeground(NAVY);
            }
        }

        fila.add(lblIzq, BorderLayout.WEST);
        fila.add(lblValor, BorderLayout.EAST);
        return fila;
    }
    // =========================================================
    // LÓGICA DE DIBUJO Y FILTRADO DE PRODUCTOS
    // =========================================================
    private void actualizarProductos() {
        // --- VALIDACIÓN ANTICRASH (NullPointerException) ---
        if (gridProductos == null) {
            return;
        }

        gridProductos.removeAll();

        String busqueda = txtBuscar.getText().trim().toLowerCase();
        int encontrados = 0;

        for (Producto p : inventario.getProductos()) {
            boolean coincideBusqueda = p.getNombre().toLowerCase().contains(busqueda) || p.getCategoria().toLowerCase().contains(busqueda);
            boolean coincideCategoria = categoriaFiltro.equals("Todas") || p.getCategoria().equalsIgnoreCase(categoriaFiltro);
            double precioActual =
                    gestorOfertas.obtenerPrecio(p);

            boolean coincidePrecio =
                    (precioMinimo < 0 || precioActual >= precioMinimo)
                            && (precioMaximo < 0 || precioActual <= precioMaximo);

            if (coincideBusqueda && coincideCategoria && coincidePrecio) {
                gridProductos.add(crearTarjeta(p));
                encontrados++;
            }
        }

        lblCantidad.setText(encontrados + " productos encontrados");
        gridProductos.revalidate();
        gridProductos.repaint();
    }

    // --- MÉTODO: Crea una tarjeta individual por producto ---
    // --- MÉTODO: Crea una tarjeta individual por producto ---
    private JPanel crearTarjeta(Producto producto) {
        PanelRedondeado tarjeta = new PanelRedondeado(16);
        tarjeta.setBackground(Color.WHITE);
        tarjeta.setLayout(new BorderLayout());
        tarjeta.setBorder(new EmptyBorder(10, 10, 10, 10));
        tarjeta.setPreferredSize(new Dimension(215, 260));

        double precioOriginal = producto.getPrecio();
        double precioOferta = gestorOfertas.obtenerPrecio(producto);
        int porcentajeDescuento = (precioOferta < precioOriginal && precioOriginal > 0)
                ? (int) Math.round(((precioOriginal - precioOferta) / precioOriginal) * 100)
                : 0;

        JLabel imagen = new JLabel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setFont(new Font("SansSerif", Font.BOLD, 11));
                FontMetrics fm = g2.getFontMetrics();

                // 1. Etiqueta roja de descuento (esquina superior izquierda)
                if (porcentajeDescuento > 0) {
                    String textoOff = "-" + porcentajeDescuento + "% OFF";
                    int ancho = fm.stringWidth(textoOff) + 14;
                    g2.setColor(new Color(215, 45, 60));
                    g2.fillRoundRect(6, 6, ancho, 20, 10, 10);
                    g2.setColor(Color.WHITE);
                    g2.drawString(textoOff, 13, 20);
                }

                // 2. Etiqueta naranja de últimas unidades (esquina superior derecha)
                int stockActual = producto.getStock();
                if (stockActual > 0 && stockActual <= 3) {
                    String textoStock = (stockActual == 1) ? "¡Última unidad!" : "¡Últimas " + stockActual + "!";
                    int ancho = fm.stringWidth(textoStock) + 14;
                    int x = getWidth() - ancho - 6;
                    g2.setColor(new Color(235, 125, 20));
                    g2.fillRoundRect(x, 6, ancho, 20, 10, 10);
                    g2.setColor(Color.WHITE);
                    g2.drawString(textoStock, x + 7, 20);
                }

                g2.dispose();
            }
        };
        imagen.setOpaque(true);
        imagen.setBackground(new Color(231, 238, 247));
        imagen.setHorizontalAlignment(SwingConstants.CENTER);
        ImageIcon icono = cargarImagen(producto.getRutaImagen());
        if (icono != null) {
            imagen.setIcon(icono);
        } else {
            imagen.setText(producto.getNombre().substring(0, 1).toUpperCase());
            imagen.setFont(new Font("SansSerif", Font.BOLD, 40));
            imagen.setForeground(NAVY);
        }
        imagen.setCursor(new Cursor(Cursor.HAND_CURSOR));
        imagen.setToolTipText("Haz clic para ver detalles del producto");
        imagen.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                mostrarDetalleProducto(producto);
            }
        });
        JPanel info = new JPanel();
        info.setOpaque(false);
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setBorder(new EmptyBorder(7, 0, 0, 0));

        JLabel nombre = new JLabel(acortar(producto.getNombre(), 34));
        nombre.setFont(new Font("SansSerif", Font.BOLD, 13));
        nombre.setForeground(NAVY);
        nombre.setToolTipText(producto.getNombre());
        nombre.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel categoria = new JLabel(producto.getCategoria());
        categoria.setForeground(GRIS);
        categoria.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel precio = new JLabel();
        if (precioOferta < precioOriginal) {
            precio.setText("<html><strike>" + formatearPesos(precioOriginal) + "</strike>  <font color='#D32F2F'><b>" + formatearPesos(precioOferta) + "</b></font></html>");
        } else {
            precio.setText(formatearPesos(precioOriginal));
        }
        precio.setFont(new Font("SansSerif", Font.BOLD, 16));
        precio.setForeground(NAVY);
        precio.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel stock = crearStock(producto);
        stock.setAlignmentX(Component.LEFT_ALIGNMENT);

        // --- FILA INFERIOR: Botón Principal + Corazón abajo a la derecha ---
        String userId = obtenerIdentificadorUsuario();
        boolean esFavorito = userId != null && gestorDeseos.estaEnListaDeseos(userId, producto.getId());

        JPanel filaBotones = new JPanel(new BorderLayout(6, 0));
        filaBotones.setOpaque(false);
        filaBotones.setAlignmentX(Component.LEFT_ALIGNMENT);
        filaBotones.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));

        JButton btnAccion;
        if (producto.getStock() == 0) {
            boolean yaSuscrito = userId != null && gestorDeseos.estaSuscrito(userId, producto.getId());
            btnAccion = crearBoton(yaSuscrito ? "🔔 Suscrito" : "🔔 Avísame", yaSuscrito ? GRIS : new Color(230, 135, 30));
            btnAccion.setEnabled(!yaSuscrito);
            btnAccion.addActionListener(e -> suscribirAvisoStock(producto));
        } else {
            btnAccion = crearBoton("Agregar al carrito", AZUL);
            btnAccion.addActionListener(e -> agregarAlCarrito(producto));
        }

        JButton btnFavorito = new JButton(esFavorito ? "♥" : "♡");
        btnFavorito.setFont(new Font("SansSerif", Font.BOLD, 17));
        btnFavorito.setForeground(esFavorito ? new Color(225, 55, 75) : GRIS);
        btnFavorito.setBackground(new Color(245, 248, 252));
        btnFavorito.setBorder(BorderFactory.createLineBorder(new Color(215, 223, 234)));
        btnFavorito.setFocusPainted(false);
        btnFavorito.setPreferredSize(new Dimension(36, 30));
        btnFavorito.setMargin(new Insets(0, 0, 0, 0));
        btnFavorito.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnFavorito.setToolTipText(esFavorito ? "Quitar de Lista de Deseos" : "Guardar en Lista de Deseos");
        btnFavorito.addActionListener(e -> alternarFavorito(producto));

        filaBotones.add(btnAccion, BorderLayout.CENTER);
        filaBotones.add(btnFavorito, BorderLayout.EAST);

        info.add(nombre);
        info.add(categoria);
        info.add(Box.createRigidArea(new Dimension(0, 3)));
        info.add(precio);
        info.add(stock);
        info.add(Box.createRigidArea(new Dimension(0, 6)));
        info.add(filaBotones);

        tarjeta.add(imagen, BorderLayout.CENTER);
        tarjeta.add(info, BorderLayout.SOUTH);

        return tarjeta;
    }

    // =========================================================
    // COMUNICACIÓN CON EL SERVIDOR (RED)
    // =========================================================
    private void procesarMensajeServidor(String mensaje) {
        if (mensaje.startsWith("ESTADO_PEDIDO;")) {

            String[] datos = mensaje.split(";", 4);

            if (datos.length != 4) {
                return;
            }

            try {

                long numeroPedido = Long.parseLong(datos[1]);
                String rutPedido = datos[2];
                String nuevoEstado = datos[3];

                String rutActual = obtenerIdentificadorUsuario();

                if (rutActual != null
                        && rutActual.equalsIgnoreCase(rutPedido)) {

                    inventario.actualizarEstadoPedido(
                            numeroPedido,
                            nuevoEstado
                    );

                    SwingUtilities.invokeLater(() -> {

                        JOptionPane.showMessageDialog(
                                this,
                                "Tu pedido #"
                                        + numeroPedido
                                        + " ahora está: "
                                        + nuevoEstado,
                                "Estado del pedido",
                                JOptionPane.INFORMATION_MESSAGE
                        );
                    });
                }

            } catch (NumberFormatException ignored) {
            }

            return;
        }


        // --- ACCIÓN: Oferta creada o actualizada por ADMIN ---
        if (mensaje.startsWith("OFERTA_ACTUALIZADA;")) {
            String[] datos = mensaje.split(";", 6);
            if (datos.length != 6) return;

            try {
                String tipo = datos[1];
                String objetivo = datos[2];
                double descuento = Double.parseDouble(datos[3]);
                long inicio = Long.parseLong(datos[4]);
                long fin = Long.parseLong(datos[5]);

                gestorOfertas.agregarOferta(tipo, objetivo, descuento, inicio, fin);

                SwingUtilities.invokeLater(() -> {
                    actualizarProductos();
                    actualizarCarrito();
                    actualizarVistaDeseos();

                    long ahora = System.currentTimeMillis();
                    String userId = obtenerIdentificadorUsuario();

                    // Solo mostramos ventanas emergentes si la oferta está vigente Y hay un usuario logueado
                    if (ahora >= inicio && ahora <= fin && userId != null) {
                        List<String> afectados = new ArrayList<>();

                        for (String idDeseo : gestorDeseos.obtenerIdsDeseosUsuario(userId)) {
                            Producto p = buscarProductoLocal(idDeseo);
                            if (p != null) {
                                boolean coincide = tipo.equalsIgnoreCase("PRODUCTO")
                                        ? p.getId().equalsIgnoreCase(objetivo)
                                        : p.getCategoria().equalsIgnoreCase(objetivo);
                                if (coincide) {
                                    afectados.add(p.getNombre() + " (" + (int) descuento + "% OFF)");
                                }
                            }
                        }

                        if (!afectados.isEmpty()) {
                            JOptionPane.showMessageDialog(
                                    this,
                                    "¡Oferta aplicada a productos de tu Lista de Deseos!\n• "
                                            + String.join("\n• ", afectados),
                                    "🏷️ ¡Oferta en tus Favoritos!",
                                    JOptionPane.INFORMATION_MESSAGE
                            );
                        } else {
                            String detalle = tipo.equalsIgnoreCase("PRODUCTO")
                                    ? "un producto seleccionado"
                                    : "la categoría " + objetivo;
                            JOptionPane.showMessageDialog(
                                    this,
                                    "¡Nueva oferta activa! " + (int) descuento + "% de descuento en " + detalle + ".",
                                    "🏷️ Nueva Oferta Disponible",
                                    JOptionPane.INFORMATION_MESSAGE
                            );
                        }
                    }
                });
            } catch (NumberFormatException e) {
                System.out.println("Error al recibir una oferta.");
            }
            return;
        }

        // --- ACCIÓN: Compra procesada correctamente ---
        if (mensaje.equals("COMPRA_OK")) {

            SwingUtilities.invokeLater(() -> {
                finalizarCompraConfirmada();
            });

            return;
        }
        // --- ACCIÓN: Actualizar tiempo límite de reserva desde el servidor ---
        if (mensaje.startsWith("TIEMPO_RESERVA;")) {
            try {
                int segundos = Integer.parseInt(mensaje.split(";")[1]);
                temporizadorCarrito.setTiempoLimiteSegundos(segundos);
                if (temporizadorCarrito.estaActivo()) {
                    temporizadorCarrito.iniciarOReiniciar();
                }
            } catch (Exception ignored) {}
            return;
        }
        // --- ACCIÓN: Notificación de reposición de stock ---
        if (mensaje.startsWith("AVISO_REPOSICION;")) {
            if (obtenerIdentificadorUsuario() == null) return;
            String[] datos = mensaje.split(";", 3);
            if (datos.length == 3) {
                SwingUtilities.invokeLater(() -> {
                    gestorDeseos.recargarDesdeCSV();
                    actualizarProductos();
                    actualizarVistaDeseos();
                    JOptionPane.showMessageDialog(
                            this,
                            "¡Buenas noticias! El producto '" + datos[2] + "' ya tiene stock disponible nuevamente.",
                            "🔔 Producto Repuesto",
                            JOptionPane.INFORMATION_MESSAGE
                    );
                });
            }
            return;
        }

        // --- ACCIÓN: Notificación de baja de precio en Lista de Deseos ---
        if (mensaje.startsWith("AVISO_BAJA_PRECIO;")) {
            if (obtenerIdentificadorUsuario() == null) return;
            String[] datos = mensaje.split(";", 5);
            if (datos.length == 5) {
                SwingUtilities.invokeLater(() -> {
                    try {
                        double anterior = Double.parseDouble(datos[3]);
                        double nuevo = Double.parseDouble(datos[4]);
                        actualizarVistaDeseos();
                        JOptionPane.showMessageDialog(
                                this,
                                "¡Bajó de precio un producto de tu Lista de Deseos!\n"
                                        + datos[2] + "\nAntes: " + formatearPesos(anterior)
                                        + "  →  Ahora: " + formatearPesos(nuevo),
                                "📉 Baja de Precio",
                                JOptionPane.INFORMATION_MESSAGE
                        );
                    } catch (NumberFormatException ignored) {}
                });
            }
            return;
        }


// --- ACCIÓN: Error al confirmar compra ---
        if (mensaje.startsWith("ERROR_COMPRA;")) {

            String motivo =
                    mensaje.substring(
                            "ERROR_COMPRA;".length()
                    );

            SwingUtilities.invokeLater(() -> {

                compraEnProceso = false;

                compraPendiente = null;
                articulosCompraPendiente = null;
                productosComprobantePendiente = null;

                subtotalOriginalCompraPendiente = 0;
                descuentoCompraPendiente = 0;
                subtotalCompraPendiente = 0;
                ivaCompraPendiente = 0;
                totalCompraPendiente = 0;

                codigoCuponCompraPendiente = "";


                // Recargar cupones porque otro cliente
                // pudo haber utilizado el último uso.
                gestorCupones.recargarCupones();


                if (cuponAplicado != null) {

                    Cupon actualizado =
                            gestorCupones.buscarPorCodigo(
                                    cuponAplicado.getCodigo()
                            );

                    if (actualizado == null
                            || !actualizado.estaVigente()
                            || !actualizado.quedanUsos()) {

                        cuponAplicado = null;

                        if (txtCupon != null) {
                            txtCupon.setText("");
                        }
                    }
                }


                actualizarCarrito();
                if (!carrito.estaVacio() && temporizadorCarrito != null) {
                    temporizadorCarrito.iniciarOReiniciar();
                }
                mostrarError(motivo);
            });

            return;
        }

        // --- ACCIÓN: Devolución Exitosa ---
        if (mensaje.startsWith("DEVOLUCION_OK;")) {
            String[] datos = mensaje.split(";");
            if (datos.length != 4) return;

            String idProducto = datos[1];
            int cantidadDevuelta;
            int nuevoStock;

            try {
                cantidadDevuelta = Integer.parseInt(datos[2]);
                nuevoStock = Integer.parseInt(datos[3]);
            } catch (NumberFormatException e) {
                return;
            }

            // HILO PRINCIPAL UI
            SwingUtilities.invokeLater(() -> {
                Producto producto = buscarProductoLocal(idProducto);
                if (producto == null) return;

                producto.setStock(nuevoStock);
                carrito.devolverProductoConfirmado(producto, cantidadDevuelta);
                actualizarCarrito();
                actualizarProductos();
                if (carrito.estaVacio()) {
                    temporizadorCarrito.detener();
                } else {
                    temporizadorCarrito.iniciarOReiniciar();
                }
            });
            return;
        }

        // --- ACCIÓN: Reserva Exitosa ---
        if (mensaje.startsWith("RESERVA_OK;")) {
            String[] datos = mensaje.split(";");
            if (datos.length != 4) return;

            String idProducto = datos[1];
            int cantidadReservada;
            int nuevoStock;

            try {
                cantidadReservada = Integer.parseInt(datos[2]);
                nuevoStock = Integer.parseInt(datos[3]);
            } catch (NumberFormatException e) {
                return;
            }

            // HILO PRINCIPAL UI
            SwingUtilities.invokeLater(() -> {
                Producto producto = buscarProductoLocal(idProducto);
                if (producto == null) return;

                producto.setStock(nuevoStock);
                carrito.agregarProductoConfirmado(producto, cantidadReservada);
                actualizarCarrito();
                actualizarProductos();
                temporizadorCarrito.iniciarOReiniciar();
            });
            return;
        }

        // --- ACCIÓN: Producto Modificado por Admin ---
        if (mensaje.startsWith("PRODUCTO_ACTUALIZADO;")) {
            String[] datos = mensaje.split(";", 7);
            if (datos.length != 7) return;

            try {
                String id = datos[1];
                String nombre = datos[2];
                double precio = Double.parseDouble(datos[3]);
                int stock = Integer.parseInt(datos[4]);
                String categoria = datos[5];
                String rutaImagen = datos[6];

                SwingUtilities.invokeLater(() -> {
                    inventario.sincronizarProductoDesdeServidor(id, nombre, precio, stock, categoria, rutaImagen);
                    actualizarCarrito();
                    actualizarProductos();
                    actualizarVistaDeseos();
                });
            } catch (NumberFormatException e) {
                return;
            }
            return;
        }

        // --- ACCIÓN: Producto Eliminado por Admin ---
        if (mensaje.startsWith("PRODUCTO_ELIMINADO;")) {
            String[] datos = mensaje.split(";");
            if (datos.length != 2) return;

            SwingUtilities.invokeLater(() -> {
                inventario.eliminarProductoDesdeServidor(datos[1]);
                actualizarProductos();
            });
            return;
        }

        // --- ACCIÓN: Stock Modificado en Vivo ---
        if (mensaje.startsWith("STOCK;")) {
            String[] datos = mensaje.split(";");
            if (datos.length != 3) return;

            String idProducto = datos[1];
            int nuevoStock;

            try {
                nuevoStock = Integer.parseInt(datos[2]);
            } catch (NumberFormatException e) {
                return;
            }

            SwingUtilities.invokeLater(() -> {
                Producto producto = buscarProductoLocal(idProducto);
                if (producto == null) return;

                producto.setStock(nuevoStock);
                actualizarProductos();
            });
            return;
        }

        // --- ACCIÓN: Sin Stock ---
        if (mensaje.startsWith("ERROR_STOCK;")) {
            String[] datos = mensaje.split(";");

            SwingUtilities.invokeLater(() -> {
                if (datos.length == 3) {
                    Producto producto = buscarProductoLocal(datos[1]);
                    try {
                        int stockReal = Integer.parseInt(datos[2]);
                        if (producto != null) producto.setStock(stockReal);
                    } catch (NumberFormatException ignored) {}
                }
                actualizarProductos();
                mostrarError("El producto ya no tiene stock disponible.");
            });
        }
        // --- ACCIÓN: El administrador forzó el vaciado del carrito ---
        if (mensaje.equals("CARRITO_VACIADO_POR_ADMIN")) {
            SwingUtilities.invokeLater(() -> {
                carrito.limpiarDespuesDeCompra();
                temporizadorCarrito.detener();
                actualizarCarrito();
                actualizarProductos();
                JOptionPane.showMessageDialog(this,
                        "Tu carrito ha sido vaciado por el Administrador.",
                        "Carrito Anulado", JOptionPane.WARNING_MESSAGE);
            });
            return;
        }
    }



    // =========================================================
    // GESTIÓN DEL CARRITO (LÓGICA)
    // =========================================================

    private double calcularSubtotalConOfertas() {

        double subtotal = 0;


        for (Map.Entry<Producto, Integer> entrada
                : carrito.getProductos().entrySet()) {

            Producto producto =
                    entrada.getKey();

            int cantidad =
                    entrada.getValue();


            double precio =
                    gestorOfertas.obtenerPrecio(
                            producto
                    );


            subtotal +=
                    precio * cantidad;
        }


        return subtotal;
    }


    private void actualizarCarrito() {
        if (panelArticulosCarrito == null) return;

        panelArticulosCarrito.removeAll();
        Map<Producto, Integer> productosCarrito = carrito.getProductos();

        for (Map.Entry<Producto, Integer> entrada : productosCarrito.entrySet()) {
            Producto producto = entrada.getKey();
            int cantidad = entrada.getValue();

            JPanel filaProducto = new JPanel(new BorderLayout(5, 0));
            filaProducto.setOpaque(false);
            filaProducto.setMaximumSize(new Dimension(Integer.MAX_VALUE, 65));

            JPanel datos = new JPanel();
            datos.setLayout(new BoxLayout(datos, BoxLayout.Y_AXIS));
            datos.setOpaque(false);

            JLabel nombre = new JLabel(producto.getNombre());
            nombre.setFont(new Font("SansSerif", Font.BOLD, 12));
            nombre.setForeground(NAVY);

            double precioUnitario =
                    gestorOfertas.obtenerPrecio(
                            producto
                    );

            JLabel precio =
                    new JLabel(
                            formatearPesos(
                                    precioUnitario * cantidad
                            )
                    );
            precio.setFont(new Font("SansSerif", Font.PLAIN, 12));
            precio.setForeground(GRIS);

            datos.add(nombre);
            datos.add(precio);

            JPanel controles = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
            controles.setOpaque(false);

            // --- BOTONES: Controles del Carrito (+, -, x) ---
            JButton btnMenos = crearBotonCarrito("-", NAVY);
            JLabel lblCantidadProducto = new JLabel(String.valueOf(cantidad));
            lblCantidadProducto.setFont(new Font("SansSerif", Font.BOLD, 13));
            JButton btnMas = crearBotonCarrito("+", AZUL);
            JButton btnEliminar = crearBotonCarrito("X", new Color(215, 60, 70));

            btnMenos.addActionListener(e -> cambiarCantidad(producto, cantidad - 1));
            btnMas.addActionListener(e -> cambiarCantidad(producto, cantidad + 1));
            btnEliminar.addActionListener(e -> eliminarDelCarrito(producto));

            if (producto.getStock() == 0) {
                btnMas.setEnabled(false);
            }

            if (compraEnProceso) {
                btnMenos.setEnabled(false);
                btnMas.setEnabled(false);
                btnEliminar.setEnabled(false);
            }

            controles.add(btnMenos);
            controles.add(lblCantidadProducto);
            controles.add(btnMas);
            controles.add(btnEliminar);

            filaProducto.add(datos, BorderLayout.CENTER);
            filaProducto.add(controles, BorderLayout.EAST);
            panelArticulosCarrito.add(filaProducto);
            panelArticulosCarrito.add(Box.createRigidArea(new Dimension(0, 8)));
        }

        // --- VISTA: Carrito Vacío ---
        if (carrito.estaVacio()) {

            cuponAplicado = null;

            if (temporizadorCarrito != null) {
                temporizadorCarrito.detener();
            }
            if (lblTemporizadorCarrito != null) {
                lblTemporizadorCarrito.setText("");
                lblTemporizadorCarrito.setVisible(false);
            }
            if (txtCupon != null) {
                txtCupon.setText("");
            }

            JLabel vacio = new JLabel("<html><center><b>Tu carrito está vacío</b><br><br>Agrega productos para comenzar</center></html>");
            vacio.setHorizontalAlignment(SwingConstants.CENTER);
            vacio.setForeground(GRIS);
            vacio.setAlignmentX(Component.CENTER_ALIGNMENT);
            panelArticulosCarrito.add(Box.createVerticalGlue());
            panelArticulosCarrito.add(vacio);
            panelArticulosCarrito.add(Box.createVerticalGlue());
        }

        // --- ACTUALIZAR TOTALES ---
        double subtotal =
                calcularSubtotalConOfertas();


        double descuento = 0;


        if (cuponAplicado != null) {

            descuento =
                    cuponAplicado.calcularDescuento(
                            subtotal
                    );
        }


        double subtotalNeto =
                subtotal - descuento;


        double iva =
                subtotalNeto * 0.19;


        double total =
                subtotalNeto + iva;

        lblCarritoTitulo.setText(
                "Mi Carrito (" + carrito.getCantidadTotal() + ")"
        );
        if (btnTabCarrito != null) {
            btnTabCarrito.setText("🛒 Mi Carrito (" + carrito.getCantidadTotal() + ")");
        }


        lblSubtotalCarrito.setText(
                "Subtotal: "
                        + formatearPesos(subtotal)
        );


        lblDescuentoCarrito.setText(
                "Descuento: -"
                        + formatearPesos(descuento)
        );


        lblSubtotalNetoCarrito.setText(
                "Subtotal neto: "
                        + formatearPesos(subtotalNeto)
        );


        lblIvaCarrito.setText(
                "IVA (19%): "
                        + formatearPesos(iva)
        );


        lblTotalCarrito.setText(
                "Total: "
                        + formatearPesos(total)
        );

        if (lblTemporizadorCarrito != null) {
            lblTemporizadorCarrito.setVisible(!carrito.estaVacio());
        }

        boolean tieneProductos =
                !carrito.estaVacio();

        boolean puedeModificar =
                tieneProductos && !compraEnProceso;


        btnComprar.setEnabled(
                puedeModificar
        );

        btnVaciarCarrito.setEnabled(
                puedeModificar
        );

        btnAplicarCupon.setEnabled(
                puedeModificar
        );

        panelArticulosCarrito.revalidate();
        panelArticulosCarrito.repaint();
    }

    private void agregarAlCarrito(Producto producto) {

        if (compraEnProceso) {
            return;
        }

        if (!conexionServidor.estaConectado()) {
            mostrarError("No hay conexión con el servidor.");
            return;
        }

        conexionServidor.solicitarReserva(
                producto.getId(),
                1
        );
    }

    private void cambiarCantidad(Producto producto, int nuevaCantidad) {
        Integer cantidadActual = carrito.getProductos().get(producto);
        if (cantidadActual == null) return;

        if (nuevaCantidad > cantidadActual) {
            int cantidadExtra = nuevaCantidad - cantidadActual;
            conexionServidor.solicitarReserva(producto.getId(), cantidadExtra);
            return;
        }

        if (nuevaCantidad < cantidadActual) {
            int cantidadADevolver = cantidadActual - nuevaCantidad;
            conexionServidor.solicitarDevolucion(producto.getId(), cantidadADevolver);
        }
    }

    private void eliminarDelCarrito(Producto producto) {
        Integer cantidad = carrito.getProductos().get(producto);
        if (cantidad == null) return;
        conexionServidor.solicitarDevolucion(producto.getId(), cantidad);
    }

    private void aplicarCupon() {

        if (carrito.estaVacio()) {

            mostrarError(
                    "Primero debe agregar productos al carrito."
            );

            return;
        }


        String codigo =
                txtCupon.getText().trim();


        if (codigo.isEmpty()) {

            mostrarError(
                    "Ingrese un código de cupón."
            );

            return;
        }


        // Actualizamos la lista por si ADMIN creó
        // un cupón después de abrir el cliente
        gestorCupones.recargarCupones();


        Cupon encontrado =
                gestorCupones.buscarPorCodigo(codigo);


        if (encontrado == null) {

            mostrarError(
                    "El cupón no existe."
            );

            return;
        }


        if (!encontrado.estaVigente()) {

            mostrarError(
                    "El cupón está vencido."
            );

            return;
        }


        if (!encontrado.quedanUsos()) {

            mostrarError(
                    "El cupón ya no tiene usos disponibles."
            );

            return;
        }


        cuponAplicado = encontrado;

        actualizarCarrito();


        JOptionPane.showMessageDialog(
                this,
                "Cupón "
                        + encontrado.getCodigo()
                        + " aplicado correctamente.",
                "Cupón aplicado",
                JOptionPane.INFORMATION_MESSAGE
        );
    }
    private void vaciarCarrito() {
        if (carrito.estaVacio()) return;

        int opcion = JOptionPane.showConfirmDialog(this, "¿Desea vaciar todo el carrito?", "Vaciar carrito", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (opcion != JOptionPane.YES_OPTION) return;

        Map<Producto, Integer> productosCarrito = carrito.getProductos();
        for (Map.Entry<Producto, Integer> entrada : productosCarrito.entrySet()) {
            conexionServidor.solicitarDevolucion(entrada.getKey().getId(), entrada.getValue());
        }
    }

    // =========================================================
    // LÓGICA FINAL DE COMPRA Y BOLETA
    // =========================================================
    private void procederCompra() {
        // Evita enviar dos compras al mismo tiempo
        if (compraEnProceso) {
            return;
        }

        // Detenemos el reloj desde el primer segundo al hacer clic en Comprar
        if (temporizadorCarrito != null) {
            temporizadorCarrito.detener();
        }

        // =========================================
        // 1. RUT DEL CLIENTE
        // =========================================
        if (sistema.getUsuarioActual() != null) {
            rutCompra = sistema.getUsuarioActual().getRut();
        } else {
            int opcionRut = JOptionPane.showConfirmDialog(
                    this,
                    "¿Desea ingresar su RUT para asociarlo a la compra?",
                    "RUT opcional",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE
            );

            if (opcionRut == JOptionPane.YES_OPTION) {
                String rutIngresado = JOptionPane.showInputDialog(
                        this,
                        "Ingrese su RUT:",
                        "Ingresar RUT",
                        JOptionPane.PLAIN_MESSAGE
                );

                if (rutIngresado == null) {
                    reanudarTemporizadorSiHayProductos();
                    return;
                }

                rutIngresado = rutIngresado.trim();

                if (rutIngresado.isEmpty()) {
                    reanudarTemporizadorSiHayProductos();
                    mostrarError("Debe ingresar un RUT o elegir comprar sin RUT.");
                    return;
                }

                rutCompra = rutIngresado;
            } else {
                rutCompra = "";
            }
        }

        // =========================================
        // 2. COMPROBAR CONEXIÓN
        // =========================================
        if (!conexionServidor.estaConectado()) {
            reanudarTemporizadorSiHayProductos();
            mostrarError("No se puede confirmar la compra porque no hay conexión con el servidor.");
            return;
        }

        // =========================================
        // 3. CALCULAR DESCUENTO, ENVÍO Y TOTAL REAL
        // =========================================
        double subtotalCompra = calcularSubtotalConOfertas();
        double descuentoCompra = 0;

        if (cuponAplicado != null) {
            descuentoCompra = cuponAplicado.calcularDescuento(subtotalCompra);
        }

        double subtotalNetoCompra = subtotalCompra - descuentoCompra;

        DialogoDespacho dialogoDespacho = new DialogoDespacho(
                this,
                gestorDespacho,
                subtotalNetoCompra,
                sistema.getUsuarioActual()
        );
        dialogoDespacho.mostrar();

        if (!dialogoDespacho.isConfirmado()) {
            reanudarTemporizadorSiHayProductos();
            return;
        }

        double costoEnvioCompra = dialogoDespacho.getCostoEnvioSeleccionado();
        String infoDespacho = dialogoDespacho.getResumenEntrega();
        carrito.setCostoEnvio(costoEnvioCompra);

        double ivaCompra = (subtotalNetoCompra + costoEnvioCompra) * 0.19;
        double totalCompra = subtotalNetoCompra + costoEnvioCompra + ivaCompra;

        // =========================================
        // 4. RESUMEN DE LA COMPRA
        // =========================================
        String resumen = "Subtotal: " + formatearPesos(subtotalCompra);

        if (cuponAplicado != null) {
            resumen += "\nCupón: " + cuponAplicado.getCodigo()
                    + "\nDescuento: -" + formatearPesos(descuentoCompra)
                    + "\nSubtotal neto: " + formatearPesos(subtotalNetoCompra);
        }

        resumen += "\nEntrega: " + infoDespacho
                + "\nEnvío: " + formatearPesos(costoEnvioCompra)
                + "\nIVA (19%): " + formatearPesos(ivaCompra)
                + "\nTotal: " + formatearPesos(totalCompra)
                + "\n\n¿Desea confirmar la compra?";

        int confirmar = JOptionPane.showConfirmDialog(
                this,
                resumen,
                "Confirmar compra",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );

        if (confirmar != JOptionPane.YES_OPTION) {
            reanudarTemporizadorSiHayProductos();
            return;
        }


        // =========================================
        // 5. LISTA DE PRODUCTOS COMPRADOS
        // =========================================

        java.util.List<String> articulosComprados =
                new ArrayList<>();


        for (Map.Entry<Producto, Integer> entrada
                : carrito.getProductos().entrySet()) {

            articulosComprados.add(
                    entrada.getValue()
                            + " x "
                            + entrada.getKey().getNombre()
            );
        }


        // =========================================
        // 6. OBTENER CÓDIGO DEL CUPÓN
        // =========================================

        String codigoCupon = "";

        if (cuponAplicado != null) {
            codigoCupon =
                    cuponAplicado.getCodigo();
        }


        // =========================================
        // 7. GUARDAR LOS DATOS COMO PENDIENTES
        // =========================================

        compraPendiente =
                new Backend.Compra(
                        rutCompra,
                        articulosComprados,
                        totalCompra,
                        codigoCupon,
                        descuentoCompra
                );


        articulosCompraPendiente =
                articulosComprados;


        subtotalOriginalCompraPendiente =
                subtotalCompra;


        descuentoCompraPendiente =
                descuentoCompra;


        // Este es el subtotal DESPUÉS del descuento
        subtotalCompraPendiente =
                subtotalNetoCompra;


        ivaCompraPendiente =
                ivaCompra;


        totalCompraPendiente =
                totalCompra;


        codigoCuponCompraPendiente =
                codigoCupon;


        infoDespachoCompraPendiente =
                infoDespacho;


        // =========================================
        // 8. ENVIAR COMPRA AL SERVIDOR
        // =========================================

        productosComprobantePendiente =
                obtenerProductosParaComprobante();

        compraEnProceso = true;

        actualizarCarrito();

        conexionServidor.confirmarCompra(
                rutCompra,
                subtotalNetoCompra,
                ivaCompra,
                totalCompra,
                descuentoCompra,
                articulosComprados,
                codigoCupon,
                compraPendiente.getNumeroPedido()
        );
    }
    private void reanudarTemporizadorSiHayProductos() {
        if (!carrito.estaVacio() && temporizadorCarrito != null) {
            temporizadorCarrito.iniciarOReiniciar();
        }
    }
    private Map<Producto, Integer> obtenerProductosParaComprobante() {

        Map<Producto, Integer> productos =
                new java.util.LinkedHashMap<>();


        for (Map.Entry<Producto, Integer> entrada
                : carrito.getProductos().entrySet()) {

            Producto original =
                    entrada.getKey();


            double precioFinal =
                    gestorOfertas.obtenerPrecio(
                            original
                    );


            Producto productoComprobante =
                    new Producto(
                            original.getNombre(),
                            precioFinal,
                            original.getStock(),
                            original.getCategoria(),
                            original.getId(),
                            original.getRutaImagen()
                    );


            productos.put(
                    productoComprobante,
                    entrada.getValue()
            );
        }


        return productos;
    }

    private void finalizarCompraConfirmada() {

        if (!compraEnProceso ||
                compraPendiente == null) {

            return;
        }


        // =========================================
        // REGISTRAR COMPRA LOCALMENTE
        // =========================================

        inventario.registrarCompra(
                compraPendiente
        );


        inventario.confirmarCompra();


        // =========================================
        // MOSTRAR COMPROBANTE
        // =========================================



        DialogoComprobante dialogoComprobante =
                new DialogoComprobante(
                        this,
                        compraPendiente,
                        productosComprobantePendiente,
                        subtotalOriginalCompraPendiente,
                        descuentoCompraPendiente,
                        subtotalCompraPendiente,
                        carrito.getCostoEnvio(),
                        infoDespachoCompraPendiente,
                        ivaCompraPendiente,
                        totalCompraPendiente
                );


        dialogoComprobante.mostrar();


        // =========================================
        // LIMPIAR CARRITO Y CUPÓN
        // =========================================

        carrito.limpiarDespuesDeCompra();
        temporizadorCarrito.detener();

        cuponAplicado = null;


        if (txtCupon != null) {
            txtCupon.setText("");
        }


        // =========================================
        // LIMPIAR DATOS TEMPORALES
        // =========================================

        rutCompra = "";

        compraPendiente = null;

        articulosCompraPendiente = null;
        productosComprobantePendiente = null;

        subtotalOriginalCompraPendiente = 0;
        descuentoCompraPendiente = 0;
        subtotalCompraPendiente = 0;
        ivaCompraPendiente = 0;
        totalCompraPendiente = 0;

        codigoCuponCompraPendiente = "";
        infoDespachoCompraPendiente = "";

        compraEnProceso = false;


        actualizarCarrito();

        actualizarProductos();
    }

    // =========================================================
    // DIÁLOGOS MENORES (Configuración y Filtros)
    // =========================================================
    private void mostrarConfiguracionConexion() {
        JTextField txtHost = new JTextField(conexionServidor.getHost(), 18);
        txtHost.setFont(new Font("SansSerif", Font.PLAIN, 14));
        txtHost.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(180, 190, 205)),
                new EmptyBorder(8, 10, 8, 10)
        ));

        JLabel ayuda = new JLabel("Usa 127.0.0.1 si el host está en este mismo PC.");
        ayuda.setFont(new Font("SansSerif", Font.PLAIN, 12));
        ayuda.setForeground(GRIS);

        JDialog dialogo = new JDialog(this, "Conectar al host", true);
        dialogo.setSize(430, 250);
        dialogo.setLocationRelativeTo(this);
        dialogo.setLayout(new BorderLayout());
        dialogo.getContentPane().setBackground(FONDO);

        JPanel cabecera = new JPanel(new BorderLayout());
        cabecera.setBackground(NAVY);
        cabecera.setBorder(new EmptyBorder(14, 20, 14, 20));
        JLabel titulo = new JLabel("Conectar al host");
        titulo.setFont(new Font("SansSerif", Font.BOLD, 18));
        titulo.setForeground(Color.WHITE);
        cabecera.add(titulo, BorderLayout.WEST);
        dialogo.add(cabecera, BorderLayout.NORTH);

        JPanel contenido = new JPanel();
        contenido.setOpaque(false);
        contenido.setLayout(new BoxLayout(contenido, BoxLayout.Y_AXIS));
        contenido.setBorder(new EmptyBorder(18, 25, 10, 25));
        JLabel etiqueta = new JLabel("IP del host:");
        etiqueta.setFont(new Font("SansSerif", Font.BOLD, 14));
        etiqueta.setForeground(NAVY);
        contenido.add(etiqueta);
        contenido.add(Box.createRigidArea(new Dimension(0, 6)));
        contenido.add(txtHost);
        contenido.add(Box.createRigidArea(new Dimension(0, 8)));
        contenido.add(ayuda);
        dialogo.add(contenido, BorderLayout.CENTER);

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        botones.setOpaque(false);
        JButton cancelar = crearBoton("Cancelar", new Color(149, 165, 166));
        JButton conectar = crearBoton("Conectar", AZUL);
        cancelar.setPreferredSize(new Dimension(105, 38));
        conectar.setPreferredSize(new Dimension(105, 38));
        final boolean[] confirmado = {false};
        cancelar.addActionListener(e -> dialogo.dispose());
        conectar.addActionListener(e -> {
            if (txtHost.getText().trim().isEmpty()) {
                mostrarError("Ingresa una IP o nombre de host.");
                return;
            }
            confirmado[0] = true;
            dialogo.dispose();
        });
        botones.add(cancelar);
        botones.add(conectar);
        dialogo.add(botones, BorderLayout.SOUTH);
        dialogo.getRootPane().setDefaultButton(conectar);
        dialogo.setVisible(true);

        if (!confirmado[0]) {
            return;
        }

        String host = txtHost.getText().trim();

        if (conexionServidor.conectar(host)) {
            conexionServidor.solicitarStockActual();
            conexionServidor.solicitarOfertas();
            if (obtenerIdentificadorUsuario() != null) {
                conexionServidor.enviarMensaje("IDENTIFICAR_USUARIO;" + obtenerIdentificadorUsuario());
            }
            JOptionPane.showMessageDialog(this, "Conectado al host " + host + ".", "Conexión exitosa", JOptionPane.INFORMATION_MESSAGE);
        } else {
            mostrarError("No se pudo conectar al host " + host + " en el puerto 65432.");
        }
    }

    private void mostrarFiltros() {
        String[] existentes = inventario.getCategoriasDisponibles();
        String[] categorias = new String[existentes.length + 1];
        categorias[0] = "Todas";
        System.arraycopy(existentes, 0, categorias, 1, existentes.length);

        JComboBox<String> cbCategoria = new JComboBox<>(categorias);
        cbCategoria.setSelectedItem(categoriaFiltro);

        JTextField txtMin = new JTextField();
        JTextField txtMax = new JTextField();
        if (precioMinimo >= 0) txtMin.setText(String.valueOf(precioMinimo));
        if (precioMaximo >= 0) txtMax.setText(String.valueOf(precioMaximo));

        Object[] contenido = {"Categoría:", cbCategoria, "Precio mínimo:", txtMin, "Precio máximo:", txtMax};

        if (JOptionPane.showConfirmDialog(this, contenido, "Filtrar productos", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;

        try {
            double min = leerPrecio(txtMin);
            double max = leerPrecio(txtMax);

            if ((min < 0 && min != -1) || (max < 0 && max != -1)) {
                mostrarError("Los precios no pueden ser negativos.");
                return;
            }
            if (min >= 0 && max >= 0 && min > max) {
                mostrarError("El precio mínimo no puede ser mayor al máximo.");
                return;
            }

            categoriaFiltro = cbCategoria.getSelectedItem().toString();
            precioMinimo = min;
            precioMaximo = max;
            actualizarProductos();

        } catch (NumberFormatException e) {
            mostrarError("Ingrese precios válidos.");
        }
    }

    // =========================================================
    // UTILIDADES GRÁFICAS Y TEXTO
    // =========================================================
    private void configurarBarraScroll(JScrollPane scroll) {
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getVerticalScrollBar().setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                thumbColor = new Color(190, 198, 205);
                trackColor = new Color(245, 247, 250);
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }
        });
    }
    private Producto buscarProductoLocal(String idProducto) {
        for (Producto producto : inventario.getProductos()) {
            if (producto.getId().equalsIgnoreCase(idProducto)) return producto;
        }
        return null;
    }

    private double leerPrecio(JTextField campo) {
        return campo.getText().trim().isEmpty() ? -1 : Double.parseDouble(campo.getText().trim());
    }

    private JLabel crearStock(Producto producto) {
        JLabel stock = new JLabel();
        if (producto.getStock() == 0) {
            stock.setText("● Agotado");
            stock.setForeground(new Color(215, 60, 70));
        } else if (producto.getStock() <= 5) {
            stock.setText("● Pocas unidades (" + producto.getStock() + ")");
            stock.setForeground(new Color(225, 140, 25));
        } else {
            stock.setText("● Disponible (" + producto.getStock() + ")");
            stock.setForeground(new Color(35, 145, 85));
        }
        return stock;
    }

    private JButton crearBoton(String texto, Color color) {
        JButton boton = new JButton(texto);
        boton.setFont(new Font("SansSerif", Font.BOLD, 13));
        boton.setForeground(Color.WHITE);
        boton.setBackground(color);
        boton.setFocusPainted(false);
        boton.setBorderPainted(false);
        boton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return boton;
    }

    private JButton crearBotonCarrito(String texto, Color color) {
        JButton boton = new JButton(texto);
        boton.setFont(new Font("SansSerif", Font.BOLD, 12));
        boton.setForeground(Color.WHITE);
        boton.setBackground(color);
        boton.setFocusPainted(false);
        boton.setBorderPainted(false);
        boton.setPreferredSize(new Dimension(35, 28));
        boton.setMargin(new Insets(0, 0, 0, 0));
        boton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return boton;
    }

    private ImageIcon cargarLogo() {
        String[] rutas = {"imagenes/logo sin fondo.png", "imagenes/Logo NEXOMARKET.jpeg", "imagenes/Logo NEXOMARKET.jpg", "imagenes/Logo NEXOMARKET.png"};
        for (String ruta : rutas) {
            File archivo = new File(ruta);
            if (archivo.isFile()) {
                return new ImageIcon(new ImageIcon(ruta).getImage().getScaledInstance(180, 75, Image.SCALE_SMOOTH));
            }
        }
        return null;
    }

    private ImageIcon cargarImagen(String ruta) {
        if (ruta == null || ruta.trim().isEmpty()) return null;
        if (cacheImagenes.containsKey(ruta)) {
            return cacheImagenes.get(ruta);
        }
        File archivo = ImagenesUtil.resolverRutaImagen(ruta);
        if (archivo == null) return null;
        ImageIcon icono = new ImageIcon(new ImageIcon(archivo.getPath()).getImage().getScaledInstance(160, 95, Image.SCALE_SMOOTH));
        cacheImagenes.put(ruta, icono);
        return icono;
    }

    private String acortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo) + "...";
    }

    private String formatearPesos(double valor) {
        return "$" + String.format("%,.0f", valor).replace(",", ".");
    }

    private void mostrarError(String mensaje) {
        JOptionPane.showMessageDialog(this, mensaje, "Error", JOptionPane.ERROR_MESSAGE);
    }
    private void cambiarVistaCliente(String nombreVista) {
        gestorVistas.show(panelContenedorVistas, nombreVista);
        estilizarPestana(btnTabTienda, nombreVista.equals("VISTA_TIENDA"));
        estilizarPestana(btnTabCarrito, nombreVista.equals("VISTA_CARRITO"));
        estilizarPestana(btnTabDeseos, nombreVista.equals("VISTA_DESEOS"));
    }

    private JButton crearBotonPestana(String texto, boolean activa) {
        JButton btn = new JButton(texto);
        btn.setFont(new Font("SansSerif", Font.BOLD, 14));
        btn.setFocusPainted(false);
        btn.setContentAreaFilled(false);
        btn.setOpaque(true);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        estilizarPestana(btn, activa);
        return btn;
    }

    private void estilizarPestana(JButton btn, boolean activa) {
        if (activa) {
            btn.setForeground(AZUL);
            btn.setBackground(new Color(245, 248, 255));
            btn.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 3, 0, AZUL),
                    new EmptyBorder(10, 22, 10, 22)
            ));
        } else {
            btn.setForeground(GRIS);
            btn.setBackground(Color.WHITE);
            btn.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 3, 0, Color.WHITE),
                    new EmptyBorder(10, 22, 10, 22)
            ));
        }
    }
    private void liberarCarritoPorExpiracion() {
        if (carrito.estaVacio()) return;

        if (conexionServidor.estaConectado()) {
            Map<Producto, Integer> productosCarrito = carrito.getProductos();
            for (Map.Entry<Producto, Integer> entrada : productosCarrito.entrySet()) {
                conexionServidor.solicitarDevolucion(entrada.getKey().getId(), entrada.getValue());
            }
        } else {
            carrito.limpiarDespuesDeCompra();
            actualizarCarrito();
            actualizarProductos();
        }

        JOptionPane.showMessageDialog(
                this,
                "El tiempo de reserva ha expirado. Los productos de tu carrito han vuelto al inventario.",
                "Carrito Expirado",
                JOptionPane.INFORMATION_MESSAGE
        );
    }
    // =========================================================
    // GESTIÓN Y VISTA DE LISTA DE DESEOS
    // =========================================================
    private String obtenerIdentificadorUsuario() {
        Usuario u = sistema.getUsuarioActual();
        if (u == null) return null;
        return (u.getRut() != null && !u.getRut().trim().isEmpty()) ? u.getRut().trim() : u.getNombre().trim();
    }

    private void alternarFavorito(Producto producto) {
        String userId = obtenerIdentificadorUsuario();
        if (userId == null) {
            JOptionPane.showMessageDialog(this, "Inicia sesión para guardar productos en tu Lista de Deseos.", "Sesión requerida", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        if (gestorDeseos.estaEnListaDeseos(userId, producto.getId())) {
            gestorDeseos.eliminarDeseo(userId, producto.getId());
        } else {
            gestorDeseos.agregarDeseo(userId, producto.getId());
        }

        if (conexionServidor.estaConectado()) {
            conexionServidor.enviarMensaje("DESEO_TOGGLE;" + userId + ";" + producto.getId());
        }

        actualizarProductos();
        actualizarVistaDeseos();
    }

    private void suscribirAvisoStock(Producto producto) {
        String userId = obtenerIdentificadorUsuario();
        if (userId == null) {
            JOptionPane.showMessageDialog(this, "Inicia sesión para suscribirte al aviso de reposición.", "Sesión requerida", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        gestorDeseos.suscribirReposicion(userId, producto.getId());
        if (conexionServidor.estaConectado()) {
            conexionServidor.enviarMensaje("SUSCRIBIR_STOCK;" + userId + ";" + producto.getId());
        }

        actualizarProductos();
        JOptionPane.showMessageDialog(this, "Te avisaremos en cuanto vuelva a haber stock de " + producto.getNombre() + ".", "Suscripción activada", JOptionPane.INFORMATION_MESSAGE);
    }

    private JPanel crearVistaDeseosDashboard() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        PanelRedondeado encabezado = new PanelRedondeado(12);
        encabezado.setBackground(NAVY);
        encabezado.setLayout(new BorderLayout());
        encabezado.setBorder(new EmptyBorder(10, 14, 10, 14));

        JLabel titulo = new JLabel("❤️ Mi Lista de Deseos");
        titulo.setFont(new Font("SansSerif", Font.BOLD, 19));
        titulo.setForeground(Color.WHITE);
        encabezado.add(titulo, BorderLayout.WEST);

        gridDeseos = new JPanel();
        gridDeseos.setOpaque(false);
        gridDeseos.setLayout(new BoxLayout(gridDeseos, BoxLayout.Y_AXIS));

        JScrollPane scroll = new JScrollPane(gridDeseos);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(14);
        configurarBarraScroll(scroll);

        panel.add(encabezado, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);

        actualizarVistaDeseos();
        return panel;
    }

    private void actualizarVistaDeseos() {
        if (gridDeseos == null) return;
        gridDeseos.removeAll();

        String userId = obtenerIdentificadorUsuario();
        if (userId == null) {
            JLabel msg = new JLabel(
                    "<html><center><b>Inicia sesión para ver tu Lista de Deseos</b><br><br>Guarda tus productos favoritos y recibe avisos si bajan de precio o vuelven a estar en stock.</center></html>",
                    SwingConstants.CENTER
            );
            msg.setFont(new Font("SansSerif", Font.PLAIN, 15));
            msg.setForeground(GRIS);
            msg.setAlignmentX(Component.CENTER_ALIGNMENT);
            msg.setMaximumSize(new Dimension(Integer.MAX_VALUE, 120));

            gridDeseos.add(Box.createVerticalGlue());
            gridDeseos.add(msg);
            gridDeseos.add(Box.createVerticalGlue());
        } else {
            List<String> ids = gestorDeseos.obtenerIdsDeseosUsuario(userId);
            if (ids.isEmpty()) {
                JLabel vacio = new JLabel(
                        "<html><center><b>Tu Lista de Deseos está vacía</b><br><br>Haz clic en el corazón (♡) de cualquier producto para guardarlo aquí.</center></html>",
                        SwingConstants.CENTER
                );
                vacio.setFont(new Font("SansSerif", Font.PLAIN, 15));
                vacio.setForeground(GRIS);
                vacio.setAlignmentX(Component.CENTER_ALIGNMENT);
                vacio.setMaximumSize(new Dimension(Integer.MAX_VALUE, 120));

                gridDeseos.add(Box.createVerticalGlue());
                gridDeseos.add(vacio);
                gridDeseos.add(Box.createVerticalGlue());
            } else {
                for (String idProd : ids) {
                    Producto p = buscarProductoLocal(idProd);
                    if (p != null) {
                        gridDeseos.add(crearFilaDeseo(p));
                        gridDeseos.add(Box.createRigidArea(new Dimension(0, 10)));
                    }
                }
            }
        }

        gridDeseos.revalidate();
        gridDeseos.repaint();
    }

    private JPanel crearFilaDeseo(Producto p) {
        PanelRedondeado fila = new PanelRedondeado(14);
        fila.setBackground(Color.WHITE);
        fila.setLayout(new BorderLayout(15, 0));
        fila.setBorder(new EmptyBorder(12, 16, 12, 16));
        fila.setMaximumSize(new Dimension(Integer.MAX_VALUE, 82));

        JPanel info = new JPanel();
        info.setOpaque(false);
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));

        JLabel lblNombre = new JLabel(p.getNombre() + "  (" + p.getCategoria() + ")");
        lblNombre.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblNombre.setForeground(NAVY);

        double precioActual = gestorOfertas.obtenerPrecio(p);
        String estadoStock = p.getStock() > 0 ? "Disponible (" + p.getStock() + " unid.)" : "Sin stock actualmente";
        JLabel lblDetalle = new JLabel(formatearPesos(precioActual) + "  •  " + estadoStock);
        lblDetalle.setFont(new Font("SansSerif", Font.PLAIN, 13));
        lblDetalle.setForeground(p.getStock() > 0 ? new Color(35, 145, 85) : new Color(215, 60, 70));

        info.add(lblNombre);
        info.add(Box.createRigidArea(new Dimension(0, 4)));
        info.add(lblDetalle);

        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        acciones.setOpaque(false);

        JButton btnMoverCarrito = crearBoton(p.getStock() > 0 ? "🛒 Mover al carrito" : "Sin stock", p.getStock() > 0 ? AZUL : GRIS);
        btnMoverCarrito.setPreferredSize(new Dimension(155, 34));
        btnMoverCarrito.setEnabled(p.getStock() > 0);
        btnMoverCarrito.addActionListener(e -> {
            agregarAlCarrito(p);
            alternarFavorito(p);
        });

        JButton btnQuitar = crearBoton("Quitar", new Color(235, 87, 87));
        btnQuitar.setPreferredSize(new Dimension(80, 34));
        btnQuitar.addActionListener(e -> alternarFavorito(p));

        acciones.add(btnMoverCarrito);
        acciones.add(btnQuitar);

        fila.add(info, BorderLayout.CENTER);
        fila.add(acciones, BorderLayout.EAST);
        return fila;
    }
    private void mostrarDetalleProducto(Producto producto) {
        JDialog dialogo = new JDialog(this, "Detalle del Producto", true);
        dialogo.setSize(780, 545);
        dialogo.setLocationRelativeTo(this);
        dialogo.setLayout(new BorderLayout());
        dialogo.getContentPane().setBackground(FONDO);

        // ==========================================
        // 1. CABECERA SUPERIOR (Estilo NexoMarket)
        // ==========================================
        JPanel contenedorCabecera = new JPanel(new BorderLayout());
        contenedorCabecera.setBackground(NAVY);

        JPanel cabecera = new JPanel(new BorderLayout(12, 0));
        cabecera.setBackground(NAVY);
        cabecera.setBorder(new EmptyBorder(14, 24, 14, 24));

        JLabel lblCategoriaTag = new JLabel("  " + producto.getCategoria().toUpperCase() + "  ");
        lblCategoriaTag.setFont(new Font("SansSerif", Font.BOLD, 11));
        lblCategoriaTag.setForeground(Color.WHITE);
        lblCategoriaTag.setOpaque(true);
        lblCategoriaTag.setBackground(AZUL);
        lblCategoriaTag.setBorder(new EmptyBorder(5, 8, 5, 8));

        JLabel lblCodigo = new JLabel("Código de producto: #" + producto.getId());
        lblCodigo.setFont(new Font("SansSerif", Font.PLAIN, 13));
        lblCodigo.setForeground(new Color(205, 215, 230));

        cabecera.add(lblCategoriaTag, BorderLayout.WEST);
        cabecera.add(lblCodigo, BorderLayout.EAST);

        JPanel lineaAcento = new JPanel();
        lineaAcento.setBackground(AZUL);
        lineaAcento.setPreferredSize(new Dimension(0, 3));

        contenedorCabecera.add(cabecera, BorderLayout.CENTER);
        contenedorCabecera.add(lineaAcento, BorderLayout.SOUTH);
        dialogo.add(contenedorCabecera, BorderLayout.NORTH);

        // ==========================================
        // 2. CONTENEDOR CENTRAL CON TARJETA REDONDEADA
        // ==========================================
        JPanel margenExterior = new JPanel(new BorderLayout());
        margenExterior.setBackground(FONDO);
        margenExterior.setBorder(new EmptyBorder(18, 22, 12, 22));

        PanelRedondeado tarjetaPrincipal = new PanelRedondeado(20);
        tarjetaPrincipal.setBackground(Color.WHITE);
        tarjetaPrincipal.setLayout(new BorderLayout(26, 0));
        tarjetaPrincipal.setBorder(new EmptyBorder(22, 24, 22, 24));

        // --- COLUMNA IZQUIERDA: VITRINA DE IMAGEN ---
        double precioOriginal = producto.getPrecio();
        double precioOferta = gestorOfertas.obtenerPrecio(producto);
        int porcentajeDescuento = (precioOferta < precioOriginal && precioOriginal > 0)
                ? (int) Math.round(((precioOriginal - precioOferta) / precioOriginal) * 100)
                : 0;

        PanelRedondeado marcoImagen = new PanelRedondeado(18) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (porcentajeDescuento > 0) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setFont(new Font("SansSerif", Font.BOLD, 12));
                    String textoOff = "-" + porcentajeDescuento + "% OFF";
                    int ancho = g2.getFontMetrics().stringWidth(textoOff) + 18;
                    g2.setColor(new Color(215, 45, 60));
                    g2.fillRoundRect(12, 12, ancho, 24, 12, 12);
                    g2.setColor(Color.WHITE);
                    g2.drawString(textoOff, 21, 28);
                    g2.dispose();
                }
            }
        };
        marcoImagen.setBackground(new Color(241, 246, 252));
        marcoImagen.setPreferredSize(new Dimension(295, 340));
        marcoImagen.setLayout(new BorderLayout());
        marcoImagen.setBorder(new EmptyBorder(16, 16, 16, 16));

        JLabel lblFoto = new JLabel();
        lblFoto.setHorizontalAlignment(SwingConstants.CENTER);
        lblFoto.setVerticalAlignment(SwingConstants.CENTER);

        File archivoImg = (producto.getRutaImagen() != null && !producto.getRutaImagen().trim().isEmpty())
                ? ImagenesUtil.resolverRutaImagen(producto.getRutaImagen())
                : null;

        if (archivoImg != null) {
            ImageIcon raw = new ImageIcon(archivoImg.getPath());
            if (raw.getIconWidth() > 0 && raw.getIconHeight() > 0) {
                double escala = Math.min(260.0 / raw.getIconWidth(), 280.0 / raw.getIconHeight());
                int nuevoAncho = Math.max(1, (int) (raw.getIconWidth() * escala));
                int nuevoAlto = Math.max(1, (int) (raw.getIconHeight() * escala));
                lblFoto.setIcon(new ImageIcon(raw.getImage().getScaledInstance(nuevoAncho, nuevoAlto, Image.SCALE_SMOOTH)));
            }
        } else {
            lblFoto.setText(producto.getNombre().substring(0, 1).toUpperCase());
            lblFoto.setFont(new Font("SansSerif", Font.BOLD, 84));
            lblFoto.setForeground(NAVY);
        }

        marcoImagen.add(lblFoto, BorderLayout.CENTER);
        tarjetaPrincipal.add(marcoImagen, BorderLayout.WEST);

        // --- COLUMNA DERECHA: INFORMACIÓN Y COMPRA ---
        JPanel contenedorDerecho = new JPanel(new BorderLayout(0, 14));
        contenedorDerecho.setOpaque(false);

        JPanel columnaInfo = new JPanel();
        columnaInfo.setOpaque(false);
        columnaInfo.setLayout(new BoxLayout(columnaInfo, BoxLayout.Y_AXIS));

        // Título del producto
        JTextArea txtNombre = new JTextArea(producto.getNombre());
        txtNombre.setFont(new Font("SansSerif", Font.BOLD, 19));
        txtNombre.setForeground(NAVY);
        txtNombre.setLineWrap(true);
        txtNombre.setWrapStyleWord(true);
        txtNombre.setEditable(false);
        txtNombre.setOpaque(false);
        txtNombre.setBorder(null);
        txtNombre.setAlignmentX(Component.LEFT_ALIGNMENT);

        // Fila de disponibilidad
        JPanel filaEstado = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        filaEstado.setOpaque(false);
        filaEstado.setAlignmentX(Component.LEFT_ALIGNMENT);
        filaEstado.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));

        JLabel lblStock = crearStock(producto);
        lblStock.setFont(new Font("SansSerif", Font.BOLD, 13));
        filaEstado.add(lblStock);

        // Caja financiera
        PanelRedondeado cajaPrecio = new PanelRedondeado(14);
        cajaPrecio.setBackground(new Color(246, 249, 253));
        cajaPrecio.setLayout(new BoxLayout(cajaPrecio, BoxLayout.Y_AXIS));
        cajaPrecio.setBorder(new EmptyBorder(12, 16, 12, 16));
        cajaPrecio.setAlignmentX(Component.LEFT_ALIGNMENT);
        cajaPrecio.setMaximumSize(new Dimension(Integer.MAX_VALUE, 115));

        JLabel lblPrecioUnitario = new JLabel();
        lblPrecioUnitario.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel lblSubInfoPrecio = new JLabel();
        lblSubInfoPrecio.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblSubInfoPrecio.setAlignmentX(Component.LEFT_ALIGNMENT);

        if (porcentajeDescuento > 0) {
            double ahorroUnitario = precioOriginal - precioOferta;
            lblPrecioUnitario.setText("<html><font size='6' color='#132848'><b>" + formatearPesos(precioOferta)
                    + "</b></font>  <strike><font size='4' color='#7A869A'>" + formatearPesos(precioOriginal) + "</font></strike></html>");
            lblSubInfoPrecio.setText("🏷️ Oferta especial: ahorras " + formatearPesos(ahorroUnitario) + " por unidad");
            lblSubInfoPrecio.setForeground(new Color(35, 145, 85));
        } else {
            lblPrecioUnitario.setText(formatearPesos(precioOriginal));
            lblPrecioUnitario.setFont(new Font("SansSerif", Font.BOLD, 24));
            lblPrecioUnitario.setForeground(NAVY);
            lblSubInfoPrecio.setText("Precio unitario neto (+ IVA en el carrito)");
            lblSubInfoPrecio.setForeground(GRIS);
        }

        JSeparator sep = new JSeparator();
        sep.setForeground(new Color(220, 228, 238));
        sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 2));

        JLabel lblTotalDinamico = new JLabel("Subtotal por 1 unid.: " + formatearPesos(precioOferta));
        lblTotalDinamico.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblTotalDinamico.setForeground(NAVY);
        lblTotalDinamico.setAlignmentX(Component.LEFT_ALIGNMENT);

        cajaPrecio.add(lblPrecioUnitario);
        cajaPrecio.add(Box.createRigidArea(new Dimension(0, 4)));
        cajaPrecio.add(lblSubInfoPrecio);
        cajaPrecio.add(Box.createRigidArea(new Dimension(0, 8)));
        cajaPrecio.add(sep);
        cajaPrecio.add(Box.createRigidArea(new Dimension(0, 8)));
        cajaPrecio.add(lblTotalDinamico);

        // Selector de cantidad con botones + y -
        int stockDisponible = producto.getStock();
        final int[] cantidadSeleccionada = {stockDisponible > 0 ? 1 : 0};

        JPanel filaCantidad = new JPanel(new BorderLayout());
        filaCantidad.setOpaque(false);
        filaCantidad.setAlignmentX(Component.LEFT_ALIGNMENT);
        filaCantidad.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        filaCantidad.setPreferredSize(new Dimension(0, 38));

        JLabel lblTextoCant = new JLabel("Cantidad a reservar:");
        lblTextoCant.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTextoCant.setForeground(NAVY);

        JPanel controlesCant = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        controlesCant.setOpaque(false);

        JButton btnMenos = crearBotonCarrito("-", NAVY);
        JLabel lblNumeroCant = new JLabel(String.valueOf(cantidadSeleccionada[0]), SwingConstants.CENTER);
        lblNumeroCant.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblNumeroCant.setForeground(NAVY);
        lblNumeroCant.setPreferredSize(new Dimension(28, 28));
        JButton btnMas = crearBotonCarrito("+", AZUL);

        boolean habilitarSelector = stockDisponible > 0 && !compraEnProceso;
        btnMenos.setEnabled(habilitarSelector && cantidadSeleccionada[0] > 1);
        btnMas.setEnabled(habilitarSelector && cantidadSeleccionada[0] < stockDisponible);

        btnMenos.addActionListener(e -> {
            if (cantidadSeleccionada[0] > 1) {
                cantidadSeleccionada[0]--;
                lblNumeroCant.setText(String.valueOf(cantidadSeleccionada[0]));
                lblTotalDinamico.setText("Subtotal por " + cantidadSeleccionada[0] + " unid.: "
                        + formatearPesos(precioOferta * cantidadSeleccionada[0]));
                btnMenos.setEnabled(cantidadSeleccionada[0] > 1);
                btnMas.setEnabled(cantidadSeleccionada[0] < stockDisponible);
            }
        });

        btnMas.addActionListener(e -> {
            if (cantidadSeleccionada[0] < stockDisponible) {
                cantidadSeleccionada[0]++;
                lblNumeroCant.setText(String.valueOf(cantidadSeleccionada[0]));
                lblTotalDinamico.setText("Subtotal por " + cantidadSeleccionada[0] + " unid.: "
                        + formatearPesos(precioOferta * cantidadSeleccionada[0]));
                btnMenos.setEnabled(cantidadSeleccionada[0] > 1);
                btnMas.setEnabled(cantidadSeleccionada[0] < stockDisponible);
            }
        });

        controlesCant.add(btnMenos);
        controlesCant.add(lblNumeroCant);
        controlesCant.add(btnMas);

        filaCantidad.add(lblTextoCant, BorderLayout.WEST);
        filaCantidad.add(controlesCant, BorderLayout.EAST);

        columnaInfo.add(txtNombre);
        columnaInfo.add(Box.createRigidArea(new Dimension(0, 6)));
        columnaInfo.add(filaEstado);
        columnaInfo.add(Box.createRigidArea(new Dimension(0, 12)));
        columnaInfo.add(cajaPrecio);
        columnaInfo.add(Box.createRigidArea(new Dimension(0, 12)));
        columnaInfo.add(filaCantidad);

        // Botones de acción principales (anclados abajo para que nunca se corten)
        JPanel filaBotones = new JPanel(new BorderLayout(10, 0));
        filaBotones.setOpaque(false);
        filaBotones.setPreferredSize(new Dimension(0, 44));

        String userId = obtenerIdentificadorUsuario();

        if (stockDisponible > 0) {
            JButton btnAgregar = crearBoton("🛒  Agregar al carrito", AZUL);
            btnAgregar.setFont(new Font("SansSerif", Font.BOLD, 14));
            btnAgregar.setPreferredSize(new Dimension(0, 44));
            btnAgregar.setEnabled(!compraEnProceso);
            btnAgregar.addActionListener(e -> {
                if (!conexionServidor.estaConectado()) {
                    mostrarError("No hay conexión con el servidor.");
                    return;
                }
                conexionServidor.solicitarReserva(producto.getId(), cantidadSeleccionada[0]);
                dialogo.dispose();
            });
            filaBotones.add(btnAgregar, BorderLayout.CENTER);
        } else {
            boolean yaSuscrito = userId != null && gestorDeseos.estaSuscrito(userId, producto.getId());
            JButton btnAvisar = crearBoton(
                    yaSuscrito ? "🔔  Suscrito al aviso" : "🔔  Avísame cuando vuelva",
                    yaSuscrito ? GRIS : new Color(230, 135, 30)
            );
            btnAvisar.setFont(new Font("SansSerif", Font.BOLD, 14));
            btnAvisar.setPreferredSize(new Dimension(0, 44));
            btnAvisar.setEnabled(!yaSuscrito);
            btnAvisar.addActionListener(e -> {
                suscribirAvisoStock(producto);
                dialogo.dispose();
            });
            filaBotones.add(btnAvisar, BorderLayout.CENTER);
        }

        boolean esFavorito = userId != null && gestorDeseos.estaEnListaDeseos(userId, producto.getId());
        JButton btnFavorito = new JButton(esFavorito ? "♥" : "♡");
        btnFavorito.setFont(new Font("SansSerif", Font.BOLD, 21));
        btnFavorito.setForeground(esFavorito ? new Color(225, 55, 75) : GRIS);
        btnFavorito.setBackground(new Color(245, 248, 252));
        btnFavorito.setBorder(BorderFactory.createLineBorder(new Color(205, 215, 230)));
        btnFavorito.setFocusPainted(false);
        btnFavorito.setPreferredSize(new Dimension(52, 44));
        btnFavorito.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnFavorito.setToolTipText(esFavorito ? "Quitar de Lista de Deseos" : "Guardar en Lista de Deseos");
        btnFavorito.addActionListener(e -> {
            alternarFavorito(producto);
            String idActual = obtenerIdentificadorUsuario();
            boolean ahoraFav = idActual != null && gestorDeseos.estaEnListaDeseos(idActual, producto.getId());
            btnFavorito.setText(ahoraFav ? "♥" : "♡");
            btnFavorito.setForeground(ahoraFav ? new Color(225, 55, 75) : GRIS);
        });
        filaBotones.add(btnFavorito, BorderLayout.EAST);

        contenedorDerecho.add(columnaInfo, BorderLayout.NORTH);
        contenedorDerecho.add(filaBotones, BorderLayout.SOUTH);

        tarjetaPrincipal.add(contenedorDerecho, BorderLayout.CENTER);
        margenExterior.add(tarjetaPrincipal, BorderLayout.CENTER);
        dialogo.add(margenExterior, BorderLayout.CENTER);

        // ==========================================
        // 3. PIE INFERIOR
        // ==========================================
        JPanel pie = new JPanel(new FlowLayout(FlowLayout.RIGHT, 22, 10));
        pie.setBackground(FONDO);

        JButton btnCerrar = crearBoton("Cerrar vista", new Color(100, 110, 125));
        btnCerrar.setPreferredSize(new Dimension(120, 36));
        btnCerrar.addActionListener(e -> dialogo.dispose());

        pie.add(btnCerrar);
        dialogo.add(pie, BorderLayout.SOUTH);

        dialogo.setVisible(true);
    }

}