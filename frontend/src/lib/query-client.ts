import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';

import { ApiError, getErrorMessage } from '@/lib/errors';

// Metadados tipados: cada hook declara as mensagens de toast; o tratamento fica centralizado aqui.
declare module '@tanstack/react-query' {
  interface Register {
    queryMeta: { errorMessage?: string };
    mutationMeta: { successMessage?: string; errorMessage?: string; silent?: boolean };
  }
}

/** 401 é tratado globalmente (limpa a sessão e redireciona); não precisa de toast. */
const isSessionError = (error: unknown) => error instanceof ApiError && error.status === 401;

export function makeQueryClient(): QueryClient {
  return new QueryClient({
    queryCache: new QueryCache({
      onError: (error, query) => {
        if (isSessionError(error) || !query.meta?.errorMessage) return;
        toast.error(getErrorMessage(error, query.meta.errorMessage), { id: `q-${query.queryHash}` });
      },
    }),
    mutationCache: new MutationCache({
      onSuccess: (_data, _variables, _context, mutation) => {
        if (mutation.meta?.successMessage) toast.success(mutation.meta.successMessage);
      },
      onError: (error, _variables, _context, mutation) => {
        if (isSessionError(error) || mutation.meta?.silent) return;
        toast.error(getErrorMessage(error, mutation.meta?.errorMessage ?? 'Não foi possível concluir a ação.'));
      },
    }),
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        // Erros 4xx são definitivos (permissão, validação, não encontrado): repetir não adianta.
        retry: (failureCount, error) => !(error instanceof ApiError && error.status >= 400 && error.status < 500) && failureCount < 2,
        refetchOnWindowFocus: false,
      },
    },
  });
}
