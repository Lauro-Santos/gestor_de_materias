package gestormaterias.dominio.materias;

/** Estado oficial da matéria (§6). Rascunho não é matéria: fica em tabela própria. */
public enum EstadoMateria {
    PROTOCOLADA,
    /** Terminal: não há reativação. A matéria pode ser importada de novo como novo registro. */
    CANCELADA
}
