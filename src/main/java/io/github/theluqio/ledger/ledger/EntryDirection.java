package io.github.theluqio.ledger.ledger;

/**
 * Accounts are seen from the bank's side: customer money is owed to the customer, so a
 * credit raises the balance and a debit lowers it. Balance = credits - debits.
 */
public enum EntryDirection {
    DEBIT,
    CREDIT
}
