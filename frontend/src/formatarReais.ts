const formatador = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

/** Formata um valor em centavos como reais (ex.: 3700 -> "R$ 37,00"). */
export function formatarReais(centavos: number): string {
  return formatador.format(centavos / 100);
}
