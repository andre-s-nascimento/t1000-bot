import { test, expect } from '@playwright/test';
import { gotoAdmin } from '../helpers/auth';

test.describe('Deep links (aliases e legacy)', () => {
  test('#copa abre Conteúdo & Automação > Copa', async ({ page }) => {
    await gotoAdmin(page, 'copa');

    await expect(page.locator('#tab-conteudo')).toHaveClass(/active/);
    await expect(page.locator('#sub-tab-copa')).toHaveClass(/active/);
    await expect(page.locator('#sub-copa')).toBeVisible();
  });

  test('#features abre Configurações > Features', async ({ page }) => {
    await gotoAdmin(page, 'features');

    await expect(page.locator('#tab-config')).toHaveClass(/active/);
    await expect(page.locator('#sub-tab-features')).toHaveClass(/active/);
  });

  test('#aniversarios abre Configurações > Aniversários', async ({ page }) => {
    await gotoAdmin(page, 'aniversarios');

    await expect(page.locator('#tab-config')).toHaveClass(/active/);
    await expect(page.locator('#sub-tab-aniversarios')).toHaveClass(/active/);
  });

  test('#monitoramento (alias) abre Monitoramento', async ({ page }) => {
    await gotoAdmin(page, 'monitoramento');

    await expect(page.locator('#tab-monitor')).toHaveClass(/active/);
  });

  test('#anuncios (alias) abre Anúncios', async ({ page }) => {
    await gotoAdmin(page, 'anuncios');

    await expect(page.locator('#tab-reminders')).toHaveClass(/active/);
  });

  test('#mensagens (legacy) continua funcionando', async ({ page }) => {
    await gotoAdmin(page, 'mensagens');

    await expect(page.locator('#tab-mensagens')).toHaveClass(/active/);
  });
});

test.describe('Estado do painel', () => {
  for (const [tab, panel, content] of [
    ['tab-monitor', 'monitor', 'Cache Stats'],
    ['tab-mod', 'moderacao', 'Aplicar Silenciamento'],
  ]) {
    test(`${panel} exibe o conteúdo após selecionar e recarregar`, async ({ page }) => {
      await gotoAdmin(page);

      await page.locator(`#${tab}`).click();
      await expect(page.locator(`#${panel}`)).toBeVisible();
      await expect(page.locator(`#${panel}`)).toContainText(content);

      await page.reload();
      await expect(page.locator(`#${tab}`)).toHaveClass(/active/);
      await expect(page.locator(`#${panel}`)).toBeVisible();
      await expect(page.locator(`#${panel}`)).toContainText(content);
    });
  }

  test('mantém a aba principal e a subaba após recarregar', async ({ page }) => {
    await gotoAdmin(page);

    await page.locator('#tab-config').click();
    await page.locator('#sub-tab-aniversarios').click();
    await page.reload();

    await expect(page.locator('#tab-config')).toHaveClass(/active/);
    await expect(page.locator('#sub-tab-aniversarios')).toHaveClass(/active/);
    await expect(page.locator('#sub-aniversarios')).toBeVisible();
  });

  test('mantém a aba selecionada após um comando com redirect', async ({ page }) => {
    await gotoAdmin(page);

    await page.locator('#tab-config').click();
    await page.locator('#sub-tab-admin').click();
    await page.route('**/admin-web/reload-auto-responses', async (route) => {
      await route.fulfill({
        status: 303,
        headers: { location: '/admin-web' },
      });
    });

    const navigation = page.waitForNavigation();
    await page.locator('form[action="/admin-web/reload-auto-responses"] button').click();
    await navigation;

    await expect(page.locator('#tab-config')).toHaveClass(/active/);
    await expect(page.locator('#sub-tab-admin')).toHaveClass(/active/);
  });

  test('preserva o tema escolhido após recarregar', async ({ page }) => {
    await gotoAdmin(page);

    const html = page.locator('html');
    const currentTheme = await html.getAttribute('data-bs-theme');
    const nextTheme = currentTheme === 'dark' ? 'light' : 'dark';

    await page.locator('.theme-toggle').click();
    await expect(html).toHaveAttribute('data-bs-theme', nextTheme);
    await page.reload();

    await expect(html).toHaveAttribute('data-bs-theme', nextTheme);
    await expect(page.locator('#themeLabel')).toHaveText(
      nextTheme === 'dark' ? 'Tema claro' : 'Tema escuro',
    );
  });
});