import { expect } from "@playwright/test";

/** CPF válido (dígitos verificadores) gerado a partir de uma base de 9 dígitos, só para testes. */
export function testCpf(base) {
  const digits = String(base).padStart(9, "0").slice(-9);
  const check = (d) => {
    let sum = 0;
    for (let i = 0; i < d.length; i++) sum += Number(d[i]) * (d.length + 1 - i);
    const rest = (sum * 10) % 11;
    return rest === 10 ? 0 : rest;
  };
  const ten = digits + check(digits);
  return ten + check(ten);
}

/** Contas sem CPF (ex.: admin de demonstração) completam o cadastro antes de comprar. */
export async function completeRegistration(page, cpf) {
  const token = decodeURIComponent((await page.context().cookies()).find((c) => c.name === "XSRF-TOKEN").value);
  const response = await page.request.put("/api/account/cadastro", {
    headers: { "X-XSRF-TOKEN": token },
    data: { cpf, maioridade: true, aceiteTermos: true },
  });
  if (!response.ok()) expect(await response.text()).toContain("já está completo");
}
