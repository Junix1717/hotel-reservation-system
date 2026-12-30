package com.hotel.reservas;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;

/** Lanza n solicitudes con una salida comun y cuenta los codigos de respuesta. */
final class Rafaga {

	private Rafaga() {
	}

	static Map<Integer, Integer> lanzar(int n, IntFunction<Api.Respuesta> solicitud) throws Exception {
		CountDownLatch listos = new CountDownLatch(n);
		CountDownLatch salida = new CountDownLatch(1);
		Map<Integer, Integer> codigos = new TreeMap<>();
		try (var hilos = Executors.newVirtualThreadPerTaskExecutor()) {
			List<Future<Integer>> futuros = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				int indice = i;
				futuros.add(hilos.submit(() -> {
					listos.countDown();
					salida.await();
					return solicitud.apply(indice).estado();
				}));
			}
			listos.await();
			salida.countDown();
			for (Future<Integer> f : futuros) {
				codigos.merge(f.get(), 1, Integer::sum);
			}
		}
		return codigos;
	}

}
