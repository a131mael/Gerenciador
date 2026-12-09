package br.com.aff.Administrativo.whatsapp;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

import javax.annotation.PostConstruct;
import javax.ejb.Schedule;
import javax.ejb.Singleton;
import javax.ejb.Startup;

/**
 * Dispara, a cada 15 minutos, a atualização do cache de conversas recentes do
 * WhatsApp (Favo) - quem faz a busca de verdade na Wati é o próprio Escolar
 * (endpoint /rest/whatsapp/atualizarCache), não esse EJB.
 *
 * Por que não chama a Wati direto daqui: o Java 8u65 (o único disponível
 * nesta Raspberry Pi) tem uma "impressão digital" de TLS antiga que o
 * Cloudflare da Wati bloqueia direto (HTTP 403 "error code: 1010" - bloqueio
 * por assinatura do cliente), mesmo com a conexão TCP/TLS funcionando
 * normalmente. O Escolar roda num ambiente mais novo onde isso já funciona.
 */
@Singleton
@Startup
public class AtualizadorConversasWhatsAppFavo {

	@PostConstruct
	public void init() {
		System.out.println("ATUALIZADOR DE CONVERSAS WHATSAPP (FAVO) SUBIU");
	}

	@Schedule(minute = "*/15", hour = "*", persistent = false)
	public void atualizar() {
		HttpURLConnection conn = null;
		try {
			URL url = new URL("http://192.168.15.19:1616/Escolar/rest/whatsapp/atualizarCache");
			conn = (HttpURLConnection) url.openConnection();
			conn.setRequestMethod("POST");
			conn.setConnectTimeout(10000);
			// pode levar perto de 2min - a Wati limita 10 requisicoes a cada 10s
			conn.setReadTimeout(180000);
			int status = conn.getResponseCode();
			System.out.println("Atualização do cache de conversas WhatsApp (Favo): HTTP " + status);
		} catch (IOException e) {
			e.printStackTrace();
		} finally {
			if (conn != null) {
				conn.disconnect();
			}
		}
	}
}
