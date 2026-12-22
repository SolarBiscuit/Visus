package dev.visus.compile;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * Visus 0.12.0: preprocesses the program files of a pack folder at the same time instead of one by one.
 * <p>
 * jcpp was the largest part of a warm load (Photon: about 600 ms of one thread for 115 files). Each file has its own
 * preprocessor and depends on nothing but its text, so the order they finish in cannot change a result. {@link #apply}
 * gives what the plain function gave, and throws what it threw, at the moment the pack asks for that file.
 * <p>
 * {@code include} (it fills a cache) runs only on the calling thread; {@code preprocess} must be safe on several.
 *
 * @param <P> the path of a file
 * @param <L> its text with every #include resolved
 */
public final class PreparedSources<P, L> implements Function<P, String> {
	private static final int THREADS = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));

	private final Function<P, L> include;
	private final Function<L, String> preprocess;
	private final Map<P, CompletableFuture<String>> ready = new HashMap<>();

	public PreparedSources(Function<P, L> include, Function<L, String> preprocess) {
		this.include = include;
		this.preprocess = preprocess;
	}

	/** Starts on {@code paths}, runs {@code body}, and drops what it did not ask for. */
	public <T> T with(Iterable<P> paths, java.util.function.Supplier<T> body) {
		AtomicInteger number = new AtomicInteger();
		ExecutorService pool = Executors.newFixedThreadPool(THREADS, task -> {
			Thread thread = new Thread(task, "Visus preprocessor #" + number.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		});
		try {
			for (P path : paths) {
				L text = include.apply(path);
				if (text != null) {
					ready.put(path, CompletableFuture.supplyAsync(() -> preprocess.apply(text), pool));
				}
			}
			return body.get();
		} finally {
			ready.clear();
			pool.shutdownNow();
		}
	}

	@Override
	public String apply(P path) {
		CompletableFuture<String> started = ready.remove(path);
		if (started != null) {
			try {
				return started.join();
			} catch (CompletionException e) {
				if (e.getCause() instanceof RuntimeException cause) throw cause;
				if (e.getCause() instanceof Error cause) throw cause;
				throw e;
			}
		}
		L text = include.apply(path);
		return text == null ? null : preprocess.apply(text);
	}
}
