package com.sva.web;

/** Validação de ids de entidade: positivos e dentro do INTEGER do PostgreSQL (senão viram 422, não 500). */
public final class Ids {

    public static final int PG_MAX_INT = Integer.MAX_VALUE;

    private Ids() {
    }

    public static int check(int id, String name) {
        if (id <= 0) {
            throw ApiException.unprocessable(name + ": Input should be greater than 0");
        }
        return id;
    }
}
