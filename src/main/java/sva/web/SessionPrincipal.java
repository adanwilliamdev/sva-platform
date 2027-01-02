package sva.web;

import java.io.Serializable;

/** O que fica guardado na sessão autenticada. */
record SessionPrincipal(int id, int version) implements Serializable {}
