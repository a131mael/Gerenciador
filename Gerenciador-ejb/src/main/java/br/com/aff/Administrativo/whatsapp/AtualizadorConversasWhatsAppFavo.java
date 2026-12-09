package br.com.aff.Administrativo.whatsapp;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.annotation.PostConstruct;
import javax.ejb.Schedule;
import javax.ejb.Singleton;
import javax.ejb.Startup;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;

import br.com.aaf.base.whats.model.ContatoWati;
import br.com.aaf.base.whats.model.MensagemWhatsapp;
import br.com.aaf.base.whats.model.MensagensWatiUtilitario;

/**
 * Mantem a tabela conversa_whatsapp_recente (banco Escolar/Favo) atualizada a
 * cada 15 minutos com as conversas ativas do WhatsApp (Wati) - so entram
 * contatos cuja ultima mensagem tem menos de 24h, depois disso sao
 * consideradas inativas e somem do cache.
 *
 * Isso tira da tela do Escolar (botao "Atualizar conversas") a necessidade de
 * chamar a Wati na hora - essa chamada e lenta (rate limit de 10 req/10s da
 * Wati, ~2min pra ~120 contatos) e nao deve acontecer durante uma requisicao
 * HTTP do usuario.
 */
@Singleton
@Startup
public class AtualizadorConversasWhatsAppFavo {

	@Inject
	private ConversaWhatsAppRecenteDao dao;

	@PostConstruct
	public void init() {
		System.out.println("ATUALIZADOR DE CONVERSAS WHATSAPP (FAVO) SUBIU");
	}

	@Schedule(minute = "*/15", hour = "*", persistent = false)
	@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
	public void atualizar() {
		System.out.println("Atualizando cache de conversas recentes do WhatsApp (Favo)......");
		try {
			List<ConversaWhatsAppRecente> novas = buscarConversasAtivas();
			dao.substituirTodas(novas);
			System.out.println("Cache de conversas do WhatsApp (Favo) atualizado: " + novas.size() + " conversas ativas.");
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	private List<ConversaWhatsAppRecente> buscarConversasAtivas() {
		List<ConversaWhatsAppRecente> resultado = new ArrayList<ConversaWhatsAppRecente>();
		MensagensWatiUtilitario util = new MensagensWatiUtilitario();
		List<ContatoWati> contatos = util.getContatosRecentes(120);

		long limiteInativo = System.currentTimeMillis() - (24L * 60 * 60 * 1000);

		int contador = 0;
		for (ContatoWati c : contatos) {
			if (c.getPhone() == null || c.getPhone().trim().isEmpty() || c.getPhone().toLowerCase().contains("x")) {
				continue;
			}

			// se a Wati ja marca o contato como sem atividade ha mais de 24h,
			// nem gasta uma chamada de getMensagens com ele
			long momentoAtividade = parseIso(c.getLastUpdated());
			if (momentoAtividade > 0 && momentoAtividade < limiteInativo) {
				continue;
			}

			List<MensagemWhatsapp> msgs = util.getMensagens(c.getPhone());
			contador++;
			// a Wati limita 10 requisicoes a cada 10s - fica 1 de folga (9) e espera
			// a janela toda passar antes de continuar
			if (contador % 9 == 0) {
				try {
					Thread.sleep(10500);
				} catch (InterruptedException ignored) {
				}
			}
			if (msgs == null || msgs.isEmpty()) {
				continue;
			}

			MensagemWhatsapp ultima = null;
			for (int i = msgs.size() - 1; i >= 0; i--) {
				if (!msgs.get(i).isTicket()) {
					ultima = msgs.get(i);
					break;
				}
			}
			if (ultima == null) {
				continue;
			}

			long momentoMensagem = momentoDaMensagem(ultima);
			if (momentoMensagem > 0 && momentoMensagem < limiteInativo) {
				continue;
			}

			ConversaWhatsAppRecente cr = new ConversaWhatsAppRecente();
			cr.setTelefone(c.getPhone());
			cr.setNomeContato(c.getFullName());
			cr.setTexto(ultima.isMidia()
					? ("[" + (ultima.isImagem() ? "imagem" : ultima.isAudio() ? "áudio" : ultima.isVideo() ? "vídeo" : "documento") + "]")
					: ultima.getText());
			cr.setMomento(momentoMensagem > 0 ? new Date(momentoMensagem) : new Date());
			cr.setNaoLida(!ultima.isOwner());
			cr.setAtualizadoEm(new Date());
			resultado.add(cr);
		}
		return resultado;
	}

	private long parseIso(String iso) {
		try {
			if (iso == null) {
				return 0;
			}
			return Instant.parse(iso).toEpochMilli();
		} catch (Exception e) {
			return 0;
		}
	}

	private long momentoDaMensagem(MensagemWhatsapp msg) {
		try {
			long ts = Long.parseLong(msg.getTimestamp());
			if (ts > 0) {
				return ts * 1000L;
			}
		} catch (Exception ignored) {
		}
		try {
			if (msg.getCreated() != null) {
				return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss").parse(msg.getCreated().substring(0, 19)).getTime();
			}
		} catch (Exception ignored) {
		}
		return 0L;
	}
}
