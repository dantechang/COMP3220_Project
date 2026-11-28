package clinic.repository;

import java.util.function.Supplier;

/**
 * Runs several storage operations as one unit: either all of them are saved or none.
 *
 * D3: a booking writes a patient (new or updated) and an appointment. Without a
 * transaction, a failure in the second write would leave the first one saved.
 */
public interface Transactions {

    /** Runs the work; if it throws, everything it stored is undone and the exception is rethrown. */
    <T> T run(Supplier<T> work);

    /** For in-memory storage, which has nothing to roll back. */
    Transactions NONE = new Transactions() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
}
