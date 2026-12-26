package com.ticketflash.payment.provider;

/** Reponses possibles du prestataire. VOIDED : cle annulee avant tout encaissement. */
public enum ProviderStatus { SUCCEEDED, DECLINED, REFUNDED, VOIDED }
