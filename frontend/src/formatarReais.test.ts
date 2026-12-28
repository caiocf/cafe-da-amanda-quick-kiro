import { describe, expect, it } from 'vitest';
import { formatarReais } from './formatarReais';

// Intl usa espaço não separável entre "R$" e o valor; normaliza para comparar.
const normal = (s: string) => s.replace(/\s/g, ' ');

describe('formatarReais', () => {
  it('formata centavos como reais com vírgula', () => {
    expect(normal(formatarReais(3700))).toBe('R$ 37,00');
    expect(normal(formatarReais(700))).toBe('R$ 7,00');
    expect(normal(formatarReais(1250))).toBe('R$ 12,50');
  });

  it('formata zero, centavos soltos e milhares', () => {
    expect(normal(formatarReais(0))).toBe('R$ 0,00');
    expect(normal(formatarReais(5))).toBe('R$ 0,05');
    expect(normal(formatarReais(123456))).toBe('R$ 1.234,56');
  });
});
