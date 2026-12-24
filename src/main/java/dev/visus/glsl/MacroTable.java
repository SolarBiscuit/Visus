package dev.visus.glsl;

/**
 * The macros defined at one point of a file, found by a piece of a character buffer, so that looking up a name makes
 * no String. Open addressing; a removed macro keeps its slot.
 */
final class MacroTable {
	private String[] names;
	private Macro[] macros;
	private int used;

	MacroTable() {
		names = new String[256];
		macros = new Macro[256];
	}

	MacroTable(MacroTable from) {
		names = from.names.clone();
		macros = from.macros.clone();
		used = from.used;
	}

	/** The hash {@link #get(char[], int, int, int)} expects: the one of {@code String}. */
	static int hash(char[] text, int start, int end) {
		int h = 0;
		for (int i = start; i < end; i++) h = 31 * h + text[i];
		return h;
	}

	private static int slot(int hash, int mask) {
		return (hash ^ hash >>> 15) & mask;
	}

	Macro get(char[] text, int start, int end, int hash) {
		int mask = names.length - 1;
		for (int i = slot(hash, mask); names[i] != null; i = i + 1 & mask) {
			String name = names[i];
			if (name.hashCode() == hash && matches(name, text, start, end)) return macros[i];
		}
		return null;
	}

	private static boolean matches(String name, char[] text, int start, int end) {
		if (name.length() != end - start) return false;
		for (int i = start; i < end; i++) {
			if (name.charAt(i - start) != text[i]) return false;
		}
		return true;
	}

	Macro get(String name) {
		return macros[find(name)];
	}

	/** The slot of {@code name}, or the free one it would take. */
	private int find(String name) {
		int mask = names.length - 1;
		int i = slot(name.hashCode(), mask);
		while (names[i] != null && !names[i].equals(name)) i = i + 1 & mask;
		return i;
	}

	void put(Macro macro) {
		int i = find(macro.name);
		if (names[i] == null) {
			if (++used * 2 > names.length) {
				grow();
				i = find(macro.name);
			}
			names[i] = macro.name;
		}
		macros[i] = macro;
	}

	void remove(char[] text, int start, int end) {
		macros[find(new String(text, start, end - start))] = null;
	}

	private void grow() {
		String[] oldNames = names;
		Macro[] oldMacros = macros;
		names = new String[oldNames.length * 2];
		macros = new Macro[oldNames.length * 2];
		for (int i = 0; i < oldNames.length; i++) {
			if (oldNames[i] != null) {
				int to = find(oldNames[i]);
				names[to] = oldNames[i];
				macros[to] = oldMacros[i];
			}
		}
	}
}
