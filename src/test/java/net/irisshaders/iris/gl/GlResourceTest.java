package net.irisshaders.iris.gl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * V-19 / M3: destroy() deleted the GL name again on every call. GL recycles names, so a second destroy could delete an
 * object created in the meantime (the build-failure cleanup and destroy() can both reach a resource).
 */
class GlResourceTest {
	static final class CountingResource extends GlResource {
		int deletes;
		boolean failNextDelete;

		CountingResource() {
			super(7);
		}

		@Override
		protected void destroyInternal() {
			deletes++;
			if (failNextDelete) {
				failNextDelete = false;
				throw new IllegalStateException("driver refused the delete");
			}
		}

		int id() {
			return getGlId();
		}
	}

	@Test
	void secondDestroyDoesNotDeleteAgain() {
		CountingResource resource = new CountingResource();

		resource.destroy();
		resource.destroy();

		assertEquals(1, resource.deletes);
	}

	@Test
	void failedDeleteIsNotRetriedAndTheResourceIsUnusable() {
		CountingResource resource = new CountingResource();
		resource.failNextDelete = true;

		assertThrows(IllegalStateException.class, resource::destroy);
		resource.destroy();

		assertEquals(1, resource.deletes);
		assertThrows(IllegalStateException.class, resource::id);
	}

	@Test
	void liveCountFollowsCreateAndFirstDestroyOnly() {
		int before = GlResource.liveCount();
		CountingResource a = new CountingResource();
		CountingResource b = new CountingResource();
		assertEquals(before + 2, GlResource.liveCount());

		a.destroy();
		a.destroy();
		assertEquals(before + 1, GlResource.liveCount());

		b.destroy();
		assertEquals(before, GlResource.liveCount());
	}
}
