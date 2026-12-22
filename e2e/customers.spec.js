import { test, expect } from "@playwright/test";
import { verificarAdmin } from "./admin.js";

test("admin finds customers and opens their history", async ({ page }) => {
  await page.goto("/login");
  await page.getByLabel("E-mail", { exact: true }).fill("admin@level.local");
  await page.getByLabel("Senha", { exact: true }).fill("AdminLocal123!");
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);
  await verificarAdmin(page, "/admin/clientes");
  await expect(page.getByRole("heading", { name: "Clientes", level: 1 })).toBeVisible();
  await expect(page.getByRole("link", { name: "Clientes" })).toHaveAttribute("aria-current", "page");
  const first = page.locator(".admin-table tbody tr a").first();
  if (await first.count()) {
    await first.click();
    await expect(page.getByRole("heading", { name: "Dados da conta" })).toBeVisible();
    await expect(page.getByRole("button", { name: /Bloquear conta|Desbloquear conta/ })).toBeVisible();
  }
});
