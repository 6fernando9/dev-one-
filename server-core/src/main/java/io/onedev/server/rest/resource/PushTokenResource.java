package io.onedev.server.rest.resource;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

import org.apache.shiro.authz.UnauthorizedException;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.onedev.commons.bootstrap.Bootstrap;
import io.onedev.server.model.User;
import io.onedev.server.rest.annotation.Api;
import io.onedev.server.security.SecurityUtils;

/**
 * Registro de tokens de dispositivo para notificaciones push. Se guarda en un
 * archivo JSON del directorio de instalación para no requerir migración de
 * esquema. El envío real (FCM/Cloud Function) se configura aparte.
 */
@Api(order=10400)
@Path("/push-tokens")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Singleton
public class PushTokenResource {

	private final ObjectMapper objectMapper;
	private final File storeFile;

	@Inject
	public PushTokenResource(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
		this.storeFile = new File(Bootstrap.installDir, "push-tokens.json");
	}

	private synchronized Map<String, Map<String, Object>> load() {
		if (!storeFile.exists())
			return new LinkedHashMap<>();
		try {
			Map<?, ?> raw = objectMapper.readValue(storeFile, Map.class);
			Map<String, Map<String, Object>> result = new LinkedHashMap<>();
			for (Map.Entry<?, ?> entry: raw.entrySet()) {
				if (entry.getValue() instanceof Map) {
					Map<String, Object> copy = new LinkedHashMap<>();
					for (Map.Entry<?, ?> field: ((Map<?, ?>) entry.getValue()).entrySet())
						copy.put(String.valueOf(field.getKey()), field.getValue());
					result.put(String.valueOf(entry.getKey()), copy);
				}
			}
			return result;
		} catch (IOException e) {
			return new LinkedHashMap<>();
		}
	}

	private synchronized void save(Map<String, Map<String, Object>> tokens) {
		try {
			File parent = storeFile.getParentFile();
			if (parent != null && !parent.exists())
				parent.mkdirs();
			objectMapper.writerWithDefaultPrettyPrinter().writeValue(storeFile, tokens);
		} catch (IOException e) {
			throw new RuntimeException("No se pudo guardar el token push", e);
		}
	}

	@Api(order=100, description="Register a device push token for the current user")
	@POST
	public Response register(@QueryParam("token") String token,
			@QueryParam("platform") String platform) {
		User user = SecurityUtils.getAuthUser();
		if (user == null)
			throw new UnauthorizedException();
		if (token == null || token.trim().isEmpty())
			return Response.status(Response.Status.BAD_REQUEST).entity("token is required").build();
		Map<String, Map<String, Object>> tokens = load();
		Map<String, Object> info = new LinkedHashMap<>();
		info.put("user", user.getName());
		info.put("platform", platform != null ? platform : "unknown");
		info.put("updatedAt", System.currentTimeMillis());
		tokens.put(token.trim(), info);
		save(tokens);
		return Response.ok().build();
	}

	@Api(order=200, description="List registered push tokens (administrators only)")
	@GET
	public List<Map<String, Object>> list() {
		if (!SecurityUtils.isAdministrator())
			throw new UnauthorizedException();
		List<Map<String, Object>> result = new ArrayList<>();
		for (Map.Entry<String, Map<String, Object>> entry: load().entrySet()) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("token", entry.getKey());
			item.putAll(entry.getValue());
			result.add(item);
		}
		return result;
	}
}
