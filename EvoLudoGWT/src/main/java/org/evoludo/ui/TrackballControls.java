//
// EvoLudo Project
//
// Copyright 2010-2026 Christoph Hauert
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//	http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// For publications in any form, you are kindly requested to attribute the
// author and project as follows:
//
//	Hauert, Christoph (<year>) EvoLudo Project, https://www.evoludo.org
//			(doi: 10.5281/zenodo.14591549 [, <version>])
//
//	<year>:    year of release (or download), and
//	<version>: optional version number (as reported in output header
//			or GUI console) to simplify replication of reported results.
//
// The formatting may be adjusted to comply with publisher requirements.
//

package org.evoludo.ui;

import com.google.gwt.core.client.JsArray;
import com.google.gwt.dom.client.Element;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.dom.client.Touch;
import com.google.gwt.event.dom.client.MouseDownEvent;
import com.google.gwt.event.dom.client.MouseDownHandler;
import com.google.gwt.event.dom.client.MouseMoveEvent;
import com.google.gwt.event.dom.client.MouseMoveHandler;
import com.google.gwt.event.dom.client.MouseUpEvent;
import com.google.gwt.event.dom.client.MouseUpHandler;
import com.google.gwt.event.dom.client.MouseWheelEvent;
import com.google.gwt.event.dom.client.MouseWheelHandler;
import com.google.gwt.event.dom.client.TouchEndEvent;
import com.google.gwt.event.dom.client.TouchEndHandler;
import com.google.gwt.event.dom.client.TouchMoveEvent;
import com.google.gwt.event.dom.client.TouchMoveHandler;
import com.google.gwt.event.dom.client.TouchStartEvent;
import com.google.gwt.event.dom.client.TouchStartHandler;
import com.google.gwt.event.shared.HandlerRegistration;
import com.google.gwt.user.client.ui.RequiresResize;
import com.google.gwt.user.client.ui.RootPanel;
import com.google.gwt.user.client.ui.Widget;

import thothbot.parallax.core.client.AnimatedScene;
import thothbot.parallax.core.client.controls.Controls;
import thothbot.parallax.core.shared.cameras.OrthographicCamera;
import thothbot.parallax.core.shared.cameras.PerspectiveCamera;
import thothbot.parallax.core.shared.core.Object3D;
import thothbot.parallax.core.shared.math.Quaternion;
import thothbot.parallax.core.shared.math.Vector2;
import thothbot.parallax.core.shared.math.Vector3;

/**
 * Trackball controls for 3D views adapted from Parallax and threejs
 * 
 * <h2>CSS Style Rules</h2> The different trackball actions of zooming, panning
 * and rotating change the style classes of the cursor through {@link Gesture}.
 * 
 * @author Christoph Hauert
 * 
 * @see <a href="http://thothbot.github.io/">http://thothbot.github.io/</a>
 * @see <a href="https://threejs.org//">https://threejs.org//</a>
 */
public class TrackballControls extends Controls implements MouseWheelHandler, MouseDownHandler, MouseUpHandler,
		MouseMoveHandler, TouchStartHandler, TouchMoveHandler, TouchEndHandler, RequiresResize {

	/**
	 * Maximum eye distance. How far you can zoom out.
	 */
	private static final double MAX_EYE_DIST = 5000.0;

	/**
	 * Square of maximum eye distance.
	 */
	private static final double MAX_EYE_DIST_SQ = MAX_EYE_DIST * MAX_EYE_DIST;

	/**
	 * Minimum eye distance. How far you can zoom in.
	 */
	private static final double MIN_EYE_DIST = 1e-4;

	/**
	 * Maximum scale of orthographic cameras. How far you can zoom out.
	 */
	private static final double MAX_SCALE = 5.0;

	/**
	 * Minimum scale of orthographic cameras. How far you can zoom in.
	 */
	private static final double MIN_SCALE = 0.025;

	/**
	 * Initial eye distance.
	 */
	private final double initialDistance;

	/**
	 * Square of minimum eye distance.
	 */
	private static final double MIN_EYE_DIST_SQ = MIN_EYE_DIST * MIN_EYE_DIST;

	/**
	 * Default increments of zoom factor (multiplicative).
	 */
	protected static final double ZOOM_INCR = 1.02;

	/**
	 * <code>true</code> if trackball controls enabled.
	 */
	private boolean isEnabled = true;

	/**
	 * Speed of rotation;
	 */
	private double rotateSpeed = 1.0;

	/**
	 * Speed for zoom.
	 */
	private double zoomSpeed = ZOOM_INCR;

	/**
	 * Utility variable to keep track of changes of zoom factor while zooming.
	 */
	private double zoomChange = 1.0;

	/**
	 * Flag indicating whether rotation is enabled.
	 */
	private boolean hasRotate = true;

	/**
	 * Flag indicating whether zooming is enabled.
	 */
	private boolean hasZoom = true;

	/**
	 * Flag indicating whether panning is enabled.
	 */
	private boolean hasPan = true;

	/**
	 * <code>true</code> if rotation is pending.
	 */
	private boolean doRotate = false;

	/**
	 * <code>true</code> if zooming is pending.
	 */
	private boolean doZoom = false;

	/**
	 * <code>true</code> if panning is pending.
	 */
	private boolean doPan = false;

	/**
	 * <code>true</code> while the pointer is dragging.
	 */
	private boolean isDragging = false;

	/**
	 * The arbiter of gestures that move (rotate or pan) or zoom the view.
	 */
	private final Gesture gesture;


	/**
	 * <code>true</code> to disable dynamic damping of changes to the view..
	 */
	private boolean isDynamicUpdate = true;

	/**
	 * Factor for dynamic damping of changes to the view.
	 */
	private double dynamicDampingFactor = 0.2;

	/**
	 * Radius of trackball. Depends on size of associated widget that displays the
	 * 3D scene.
	 */
	private double radius;

	/**
	 * Target point eye is looking at.
	 */
	private Vector3 target;

	/**
	 * Location of eye.
	 */
	private Vector3 eye;

	/**
	 * Starting coordinates on trackball for rotations.
	 */
	private Vector3 rotateStart;

	/**
	 * End coordinates on trackball for rotations.
	 */
	private Vector3 rotateEnd;

	/**
	 * Starting position of the pointer (in pixels) for panning.
	 */
	private Vector2 panStart;

	/**
	 * End position of the pointer (in pixels) for panning.
	 */
	private Vector2 panEnd;

	/**
	 * Reference to mouse wheel event handler for interacting with 3D view.
	 */
	private HandlerRegistration mouseWheelHandler;

	/**
	 * Reference to mouse down event handler for interacting with 3D view.
	 */
	private HandlerRegistration mouseDownHandler;

	/**
	 * Reference to mouse move event handler for interacting with 3D view.
	 */
	private HandlerRegistration mouseMoveHandler;

	/**
	 * Reference to mouse up event handler for interacting with 3D view.
	 */
	private HandlerRegistration mouseUpHandler;

	/**
	 * Reference to touch start event handler for interacting with 3D view.
	 */
	private HandlerRegistration touchStartHandler;

	/**
	 * Reference to touch move event handler for interacting with 3D view.
	 */
	private HandlerRegistration touchMoveHandler;

	/**
	 * Reference to touch end event handler for interacting with 3D view.
	 */
	private HandlerRegistration touchEndHandler;

	/**
	 * Creates a new instance of TrackballControls for the 3D scene displayed in
	 * <code>widget</code> as seen from the <code>camera</code>.
	 * 
	 * @param camera the camera of the rendered 3D scene
	 * @param widget the view that displays the 3D scene and listens for pointer and
	 *               touch events
	 * @param initialDistance the distance of the camera from the origin after a
	 *               {@link #reset()}
	 */
	public TrackballControls(Object3D camera, Widget widget, double initialDistance) {
		super(camera, widget);
		this.initialDistance = initialDistance;
		gesture = new Gesture(widget.getElement());

		if (widget.getClass() != RootPanel.class)
			widget.getElement().setAttribute("tabindex", "-1");

		target = new Vector3();
		eye = new Vector3();
		rotateStart = new Vector3();
		rotateEnd = new Vector3();
		panStart = new Vector2();
		panEnd = new Vector2();
	}

	/**
	 * Initialize and register mouse and touch handlers.
	 */
	public void load() {
		Widget widget = getWidget();
		// register mouse handlers
		mouseWheelHandler = widget.addDomHandler(this, MouseWheelEvent.getType());
		mouseDownHandler = widget.addDomHandler(this, MouseDownEvent.getType());
		mouseMoveHandler = widget.addDomHandler(this, MouseMoveEvent.getType());
		mouseUpHandler = widget.addDomHandler(this, MouseUpEvent.getType());
		// register touch handlers
		touchStartHandler = widget.addDomHandler(this, TouchStartEvent.getType());
		touchMoveHandler = widget.addDomHandler(this, TouchMoveEvent.getType());
		touchEndHandler = widget.addDomHandler(this, TouchEndEvent.getType());
		// set radius
		onResize();
	}

	/**
	 * Remove mouse and touch handlers.
	 */
	public void unload() {
		isDragging = false;
		gesture.release();
		for (HandlerRegistration handler : new HandlerRegistration[] { mouseWheelHandler, mouseDownHandler,
				mouseMoveHandler, mouseUpHandler, touchStartHandler, touchMoveHandler, touchEndHandler }) {
			if (handler != null)
				handler.removeHandler();
		}
	}

	/**
	 * Check if trackball controls are enabled.
	 * 
	 * @return <code>true</code> if enabled
	 */
	public boolean isEnabled() {
		return isEnabled;
	}

	/**
	 * Enable/disable trackball controls (default: enabled).
	 * 
	 * @param isEnabled enable trackball controls if <code>true</code>
	 */
	public void setEnabled(boolean isEnabled) {
		this.isEnabled = isEnabled;
	}

	/**
	 * Set rotation speed (default: <code>1.0</code>).
	 * 
	 * @param rotateSpeed the speed to rotate 3D view
	 */
	public void setRotateSpeed(double rotateSpeed) {
		this.rotateSpeed = rotateSpeed;
	}

	/**
	 * Set zoom speed (default: <code>1.2</code>).
	 * 
	 * @param zoomSpeed the speed to zoom 3D view
	 */
	public void setZoomSpeed(double zoomSpeed) {
		this.zoomSpeed = zoomSpeed;
	}

	/**
	 * Enable/disable rotation (default: enabled).
	 * 
	 * @param rotate enables rotation if <code>true</code>
	 */
	public void setRotate(boolean rotate) {
		this.hasRotate = rotate;
	}

	/**
	 * Enable/disable zoom (default: enabled).
	 * 
	 * @param zoom enables zoom if <code>true</code>
	 */
	public void setZoom(boolean zoom) {
		this.hasZoom = zoom;
	}

	/**
	 * Enable/disable pan (default: enabled).
	 * 
	 * @param pan enables panning if <code>true</code>
	 */
	public void setPan(boolean pan) {
		this.hasPan = pan;
	}

	/**
	 * Enable/disable dynamic moving of 3D view (default: enabled).
	 * 
	 * @param dynamic enables dynamic updates of 3D view if <code>true</code>
	 */
	public void setDynamicUpdate(boolean dynamic) {
		this.isDynamicUpdate = dynamic;
	}

	/**
	 * Set dynamic damping factor (default: <code>0.2</code>).
	 * 
	 * @param dynamicDampingFactor the factor for dynamic damping of
	 */
	public void setDynamicDampingFactor(double dynamicDampingFactor) {
		this.dynamicDampingFactor = dynamicDampingFactor;
	}

	/**
	 * Get the target point where the eye is looking.
	 * 
	 * @return the target point
	 */
	public Vector3 getTarget() {
		return target;
	}

	/**
	 * Set the target point where the eye is looking.
	 * 
	 * @param target the new target for the eye
	 */
	public void setTarget(Vector3 target) {
		this.target = target;
	}

	/**
	 * Update the view of the 3D scene. Perform rotations, zooming and panning as
	 * requested.
	 * <p>
	 * <strong>Note:</strong> This method must be called in the
	 * {@link AnimatedScene#onUpdate} method.
	 */
	public void update() {
		eye.copy(getObject().getPosition()).sub(target);

		if (doRotate) {
			rotateCamera();
			doRotate = false;
		}
		if (doZoom) {
			zoomCamera();
			doZoom = false;
		}
		if (doPan) {
			panCamera();
			doPan = false;
		}

		getObject().getPosition().add(target, eye);
		getObject().lookAt(target);
	}

	/**
	 * Reset the camera: look at the origin along the {@code z}-axis from the
	 * initial distance, without rotation, panning or zooming.
	 */
	public void reset() {
		doRotate = doZoom = doPan = false;
		rotateStart.copy(rotateEnd);
		panStart.copy(panEnd);
		target.set(0.0, 0.0, 0.0);
		Object3D camera = getObject();
		camera.getPosition().set(0.0, 0.0, initialDistance);
		camera.getUp().set(0.0, 1.0, 0.0);
		camera.getScale().set(1.0, 1.0, 1.0);
		camera.lookAt(target);
		camera.updateMatrix();
	}

	/**
	 * Set zoom factor.
	 * 
	 * @param zoom the new zoom factor
	 */
	public void zoom(double zoom) {
		zoomChange = zoom;
		doZoom = true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Adjusts the radius of the (virtual) trackball.
	 */
	@Override
	public void onResize() {
		int width = getWidget().getOffsetWidth();
		int height = getWidget().getOffsetHeight();
		// widget not yet ready - leave radius unchanged (onResize is called when view
		// gets activated (why?) but widget returns zero dimensions)
		if (width == 0 && height == 0)
			return;
		radius = Math.sqrt(width * width + height * height);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Zooms the 3D view. Zooming is disabled while moving the view and shortly
	 * after moving ended.
	 *
	 * @see Gesture#WHEEL_GRACE_MSEC
	 */
	@Override
	public void onMouseWheel(MouseWheelEvent event) {
		if (!hasZoom)
			return;
		event.preventDefault();
		double dy = event.getNativeDeltaY();
		if (dy == 0.0 || !gesture.wheel())
			return;
		zoomChange = Math.pow(zoomSpeed, dy);
		doZoom = true;
		gesture.zooming(dy < 0);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Marks the potential start of updates to the view of the 3D scene. The view
	 * captures the mouse until the button is released, such that rotating or
	 * panning continues even if the mouse leaves the view.
	 *
	 * @see Gesture#capture()
	 */
	@Override
	public void onMouseDown(MouseDownEvent event) {
		if (!hasRotate && !hasPan)
			return;
		isDragging = event.getNativeButton() == NativeEvent.BUTTON_LEFT;
		if (!isDragging)
			return;

		gesture.capture();
		if (hasRotate)
			rotateStart = getMouseProjectionOnBall(event.getX(), event.getY());
		if (hasPan)
			panStart.set(event.getX(), event.getY());
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * If the left mouse button was released this marks the end updates to the view
	 * of the 3D scene.
	 */
	@Override
	public void onMouseUp(MouseUpEvent event) {
		if (event.getNativeButton() != NativeEvent.BUTTON_LEFT)
			return;
		isDragging = false;
		gesture.release();
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * If the left mouse button is down, this dragging rotates or pans (if Shift-key
	 * is pressed) the view of the 3D scene. Pressing or releasing the Shift-key
	 * while dragging switches between the two.
	 */
	@Override
	public void onMouseMove(MouseMoveEvent event) {
		if (!isDragging)
			return;
		if (!Gesture.isPrimaryButtonDown(event.getNativeEvent())) {
			// button released without mouse up event, e.g. outside of the window
			isDragging = false;
			gesture.release();
			return;
		}

		boolean isShift = event.isShiftKeyDown();
		if (isShift) {
			if (!hasPan)
				return;
			panEnd.set(event.getX(), event.getY());
			doPan = true;
			// continue from here if rotating resumes
			if (hasRotate && !doRotate)
				rotateStart = getMouseProjectionOnBall(event.getX(), event.getY());
			gesture.move(Gesture.Move.VIEW);
		} else {
			if (!hasRotate)
				return;
			rotateEnd = getMouseProjectionOnBall(event.getX(), event.getY());
			doRotate = true;
			// continue from here if panning resumes
			if (!doPan)
				panStart.set(event.getX(), event.getY());
			gesture.move(Gesture.Move.ROTATE);
		}
	}

	/**
	 * Helper variable to keep track of the distance of two touches between
	 * subsequent touch events.
	 */
	private double pinchZoom;

	/**
	 * {@inheritDoc}
	 * <p>
	 * Marks the potential start of updates to the view of the 3D scene.
	 */
	@Override
	public void onTouchStart(TouchStartEvent event) {
		JsArray<Touch> touches = event.getTouches();
		int nTouches = touches.length();
		if (nTouches == 1 && hasRotate)
			rotateStart = getTouchProjectionOnBall(touches);
		else if (nTouches == 2 && (hasZoom || hasPan)) {
			// start of pinching; don't signal zooming or panning just yet
			pinchZoom = getPinchDistance(touches);
			doZoom = false;
			panStart = getTouchCenter(touches);
			doPan = false;
		} else
			return;
		event.preventDefault();
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * For one-finger touch rotate the view and for two-finger touch zoom (pinch)
	 * and pan (move) the view of the 3D scene.
	 */
	@Override
	public void onTouchMove(TouchMoveEvent event) {
		JsArray<Touch> touches = event.getTouches();
		int nTouches = touches.length();
		if (nTouches == 1 && hasRotate) {
			rotateEnd = getTouchProjectionOnBall(touches);
			doRotate = true;
		} else if (nTouches == 2 && (hasZoom || hasPan)) {
			if (hasPan) {
				// moving the pinch pans the view
				panEnd = getTouchCenter(touches);
				doPan = true;
			}
			double zoom = getPinchDistance(touches);
			if (hasZoom && zoom > 0.0) {
				// accumulate changes until the next update of the scene
				double change = pinchZoom / zoom;
				zoomChange = doZoom ? zoomChange * change : change;
				pinchZoom = zoom;
				doZoom = true;
			}
		} else
			return;
		event.preventDefault();
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * At least one touch ended. Marks the end of zooming but if one touch remains
	 * get ready to rotate the 3D scene.
	 */
	@Override
	public void onTouchEnd(TouchEndEvent event) {
		JsArray<Touch> touches = event.getTouches();
		// went from two touches to one touch - record position to prevent jumps
		if (hasRotate && touches.length() == 1)
			rotateStart = getTouchProjectionOnBall(touches);
	}

	/**
	 * Convert the position of the first of the {@code touches} to coordinates on
	 * the (virtual) trackball, see {@link #getMouseProjectionOnBall(int, int)}.
	 *
	 * @param touches the touches
	 * @return coordinates of the touch on the trackball
	 */
	private Vector3 getTouchProjectionOnBall(JsArray<Touch> touches) {
		Element ref = getWidget().getElement();
		return getMouseProjectionOnBall(touches.get(0).getRelativeX(ref), touches.get(0).getRelativeY(ref));
	}

	/**
	 * Get the distance between the first two {@code touches}.
	 *
	 * @param touches the touches
	 * @return the distance between the touches
	 */
	private static double getPinchDistance(JsArray<Touch> touches) {
		double dx = (double) touches.get(0).getClientX() - touches.get(1).getClientX();
		double dy = (double) touches.get(0).getClientY() - touches.get(1).getClientY();
		return Math.sqrt(dx * dx + dy * dy);
	}

	/**
	 * Get the center of two {@code touches}. This is used for panning.
	 *
	 * @param touches the touches
	 * @return the center in pixels (relative to widget)
	 */
	private Vector2 getTouchCenter(JsArray<Touch> touches) {
		Element ref = getWidget().getElement();
		return new Vector2(0.5 * (touches.get(0).getRelativeX(ref) + touches.get(1).getRelativeX(ref)),
				0.5 * (touches.get(0).getRelativeY(ref) + touches.get(1).getRelativeY(ref)));
	}

	/**
	 * The mouse coordinates on the virtual trackball.
	 */
	private Vector3 mouseOnBall = new Vector3();

	/**
	 * Convert pointer coordinates to coordinates on (virtual) trackball (unit
	 * sphere). This is used for rotation.
	 * 
	 * @param clientX the horizontal pointer coordinate (relative to widget)
	 * @param clientY the vertical pointer coordinate (relative to widget)
	 * @return coordinates of pointer on trackball
	 */
	private Vector3 getMouseProjectionOnBall(int clientX, int clientY) {
		mouseOnBall.set((clientX - getWidget().getOffsetWidth() * 0.5) / radius,
				(getWidget().getOffsetHeight() * 0.5 - clientY) / radius, 0.0);

		double length = mouseOnBall.length();
		if (length > 1.0)
			mouseOnBall.normalize();
		else
			mouseOnBall.setZ(Math.sqrt(1.0 - length * length));

		eye.copy(getObject().getPosition()).sub(target);

		Vector3 projection = getObject().getUp().clone().setLength(mouseOnBall.getY());
		projection.add(getObject().getUp().clone().cross(eye).setLength(mouseOnBall.getX()));
		projection.add(eye.setLength(mouseOnBall.getZ()));

		return projection;
	}

	/**
	 * Shift the camera and the target such that the scene, at the distance of the
	 * target, follows the pointer.
	 */
	private void panCamera() {
		double perPixel = getUnitsPerPixel();
		double dx = (panEnd.getX() - panStart.getX()) * perPixel;
		double dy = (panEnd.getY() - panStart.getY()) * perPixel;
		panStart.copy(panEnd);
		Vector3 up = getObject().getUp().clone().normalize();
		Vector3 pan = eye.clone().cross(up).normalize().multiply(dx);
		pan.add(up.multiply(dy));
		target.add(pan);
	}

	/**
	 * Get the size of a pixel in world coordinates at the distance of the target.
	 *
	 * @return the size of a pixel
	 */
	private double getUnitsPerPixel() {
		Object3D camera = getObject();
		int height = Math.max(1, getWidget().getOffsetHeight());
		if (camera instanceof PerspectiveCamera)
			return 2.0 * eye.length() * Math.tan(Math.toRadians(0.5 * ((PerspectiveCamera) camera).getFov())) / height;
		if (camera instanceof OrthographicCamera) {
			OrthographicCamera ortho = (OrthographicCamera) camera;
			return (ortho.getTop() - ortho.getBottom()) * camera.getScale().getY() / height;
		}
		return 0.0;
	}

	/**
	 * Update eye and target for zooming.
	 */
	private void zoomCamera() {
		Object3D camera = getObject();
		if (camera instanceof PerspectiveCamera) {
			eye.multiply(zoomChange);
			double eyedist2 = eye.lengthSq();
			if (eyedist2 > MAX_EYE_DIST_SQ)
				eye.setLength(MAX_EYE_DIST);
			else if (eyedist2 < MIN_EYE_DIST_SQ)
				eye.setLength(MIN_EYE_DIST);
			return;
		}
		if (camera instanceof OrthographicCamera) {
			double zoom = camera.getScale().multiply(zoomChange).getZ();
			if (zoom > MAX_SCALE)
				camera.getScale().set(MAX_SCALE, MAX_SCALE, MAX_SCALE);
			else if (zoom < MIN_SCALE)
				camera.getScale().set(MIN_SCALE, MIN_SCALE, MIN_SCALE);
			camera.updateMatrix();
		}
	}

	/**
	 * Update eye and target for (dynamical) rotating.
	 */
	private void rotateCamera() {
		double angle = Math.acos(rotateStart.dot(rotateEnd) / (rotateStart.length() * rotateEnd.length()));
		if (angle > 0.0) {
			Vector3 axis = (new Vector3()).cross(rotateStart, rotateEnd).normalize();
			Quaternion quaternion = new Quaternion();

			angle *= rotateSpeed;
			quaternion.setFromAxisAngle(axis, -angle);
			quaternion.multiplyVector3(eye);
			quaternion.multiplyVector3(getObject().getUp());
			quaternion.multiplyVector3(rotateEnd);

			if (isDynamicUpdate) {
				quaternion.setFromAxisAngle(axis, angle * (dynamicDampingFactor - 1.0));
				quaternion.multiplyVector3(rotateStart);
			} else {
				rotateStart = rotateEnd;
			}
		}
	}
}
