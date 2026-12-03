package org.example.ontouml.validation.papyrus;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.transaction.NotificationFilter;
import org.eclipse.emf.transaction.ResourceSetChangeEvent;
import org.eclipse.emf.transaction.ResourceSetListener;
import org.eclipse.emf.transaction.ResourceSetListenerImpl;
import org.eclipse.emf.transaction.TransactionalEditingDomain;
import org.eclipse.emf.transaction.TransactionalEditingDomainEvent;
import org.eclipse.emf.transaction.TransactionalEditingDomainListener;
import org.eclipse.emf.transaction.TransactionalEditingDomainListenerImpl;
import org.eclipse.emf.transaction.util.TransactionUtil;

/**
 * At most one validation session per editing domain. A session starts in the before-validation hook
 * (or, if a validation runs without hooks, at its first constraint callback) and is released, at the
 * latest, when the after-validation hook runs, when the next validation of the same domain starts,
 * or when the domain is disposed. A committed change to the domain makes a session stale, so it is
 * never reused for a different model state.
 */
final class Sessions {
    private static final Map<TransactionalEditingDomain, Entry> SESSIONS = new HashMap<>();

    /** What the most recent session evaluated, without any reference to its model. */
    private static volatile ValidationProbe.Run lastRun;

    private Sessions() {
    }

    private record Entry(ValidationSession session, ResourceSetListener changes,
            TransactionalEditingDomainListener lifecycle) {
    }

    /** Starts a session for a validation of the element; returns null when OntoUML does not apply. */
    static ValidationSession start(EObject validated) {
        TransactionalEditingDomain domain = TransactionUtil.getEditingDomain(validated);
        if (domain == null) {
            return null;
        }
        release(domain);
        if (!PapyrusRules.isOntoUmlModel(validated)) {
            return null;
        }
        return register(ValidationSession.evaluate(domain, validated));
    }

    /**
     * The session that answers for the element. Without a current session (a validation that ran
     * no hooks), starts one for the element's whole model.
     */
    static ValidationSession forElement(EObject element) {
        TransactionalEditingDomain domain = TransactionUtil.getEditingDomain(element);
        if (domain == null) {
            return null;
        }
        synchronized (SESSIONS) {
            Entry entry = SESSIONS.get(domain);
            if (entry != null && !entry.session().isStale() && entry.session().covers(element)) {
                return entry.session();
            }
        }
        return start(EcoreUtil.getRootContainer(element));
    }

    /** Releases the domain's session, if any, and the listeners it registered. */
    static void release(TransactionalEditingDomain domain) {
        Entry entry;
        synchronized (SESSIONS) {
            entry = SESSIONS.remove(domain);
        }
        if (entry != null) {
            domain.removeResourceSetListener(entry.changes());
            var lifecycle = TransactionUtil.getAdapter(domain, TransactionalEditingDomain.Lifecycle.class);
            if (lifecycle != null) {
                lifecycle.removeTransactionalEditingDomainListener(entry.lifecycle());
            }
        }
    }

    static void releaseFor(EObject element) {
        TransactionalEditingDomain domain = TransactionUtil.getEditingDomain(element);
        if (domain != null) {
            release(domain);
        }
    }

    /** For tests: whether a domain currently holds a session. */
    static boolean holds(TransactionalEditingDomain domain) {
        synchronized (SESSIONS) {
            return SESSIONS.containsKey(domain);
        }
    }

    /** For tests: how many domains hold a session. */
    static int count() {
        synchronized (SESSIONS) {
            return SESSIONS.size();
        }
    }

    static ValidationProbe.Run lastRun() {
        return lastRun;
    }

    private static ValidationSession register(ValidationSession session) {
        lastRun = new ValidationProbe.Run(Set.copyOf(session.enabledRules()), Set.copyOf(session.evaluatedRules()),
                session.findingCount(), session.failure() == null ? null : session.failure().kind().name());
        TransactionalEditingDomain domain = session.domain();
        ResourceSetListener changes = new ResourceSetListenerImpl(NotificationFilter.NOT_TOUCH) {
            @Override
            public boolean isPostcommitOnly() {
                return true;
            }

            @Override
            public void resourceSetChanged(ResourceSetChangeEvent event) {
                session.markStale();
            }
        };
        TransactionalEditingDomainListener lifecycle = new TransactionalEditingDomainListenerImpl() {
            @Override
            public void editingDomainDisposing(TransactionalEditingDomainEvent event) {
                release(domain);
            }
        };
        domain.addResourceSetListener(changes);
        var adapter = TransactionUtil.getAdapter(domain, TransactionalEditingDomain.Lifecycle.class);
        if (adapter != null) {
            adapter.addTransactionalEditingDomainListener(lifecycle);
        }
        synchronized (SESSIONS) {
            SESSIONS.put(domain, new Entry(session, changes, lifecycle));
        }
        return session;
    }
}
