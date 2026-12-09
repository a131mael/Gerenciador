package br.com.aff.Administrativo.whatsapp;

import java.util.List;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
public class ConversaWhatsAppRecenteDao {

	@PersistenceContext(unitName = "EscolarDS")
	private EntityManager em;

	/**
	 * Substitui todo o conteudo da tabela pela lista atual de conversas ativas.
	 * Transacao curta e isolada (o EJB container abre e fecha a transacao so
	 * nessa chamada) - a busca na Wati, que demora minutos por causa do rate
	 * limit, acontece toda ANTES disso, fora de qualquer transacao de banco.
	 */
	public void substituirTodas(List<ConversaWhatsAppRecente> novas) {
		em.createQuery("DELETE FROM ConversaWhatsAppRecente").executeUpdate();
		for (ConversaWhatsAppRecente c : novas) {
			em.merge(c);
		}
	}
}
