package io.onedev.server.web.component.configuration.mobilehandoff;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.tika.mime.MediaType;
import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.image.Image;
import org.apache.wicket.markup.html.panel.GenericPanel;
import org.apache.wicket.model.Model;
import org.apache.wicket.request.resource.AbstractResource;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;

import io.onedev.server.web.component.modal.ModalPanel;

/**
 * Pequeño panel con código QR para abrir un recurso SCM en la app móvil
 * (handoff web -> móvil).
 */
public class MobileHandoffPanel extends GenericPanel<String> {

	private static final long serialVersionUID = 1L;
	private static final int QR_CODE_SIZE = 200;

	private final ModalPanel modal;

	public MobileHandoffPanel(String id, String link, ModalPanel modal) {
		super(id, Model.of(link));
		this.modal = modal;
	}

	@Override
	protected void onInitialize() {
		super.onInitialize();
		add(new AjaxLink<Void>("close") {

			private static final long serialVersionUID = 1L;

			@Override
			public void onClick(AjaxRequestTarget target) {
				modal.close();
			}

		});
		add(new Image("qr", new AbstractResource() {
			private static final long serialVersionUID = 1L;

			@Override
			protected ResourceResponse newResourceResponse(Attributes attributes) {
				ResourceResponse response = new ResourceResponse();
				response.setContentType(MediaType.image("png").toString());
				response.disableCaching();
				response.setWriteCallback(new WriteCallback() {
					@Override
					public void writeData(Attributes attributes) throws IOException {
						try {
							var matrix = new MultiFormatWriter().encode(
									getModelObject(), BarcodeFormat.QR_CODE,
									QR_CODE_SIZE, QR_CODE_SIZE);
							var out = new ByteArrayOutputStream();
							MatrixToImageWriter.writeToStream(matrix, "PNG", out);
							attributes.getResponse().write(out.toByteArray());
						} catch (WriterException e) {
							throw new IOException(e);
						}
					}
				});
				return response;
			}
		}));
		add(new Label("link", getModel()));
	}
}
